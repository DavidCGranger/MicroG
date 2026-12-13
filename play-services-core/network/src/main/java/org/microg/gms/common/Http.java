/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gms.common;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.SystemClock;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.security.GeneralSecurityException;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.X509TrustManager;

import okhttp3.Dns;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.internal.tls.OkHostnameVerifier;
import oldandroid.dns.SecureDns;
import oldandroid.http3.Http3;
import oldandroid.tls.ModernOkHttp;
import oldandroid.tls.ModernTls;

/**
 * microG's own connections, the same on every Android version: HTTP/3 or HTTP/2, TLS 1.3 with the bundled Conscrypt,
 * Mozilla's root certificates, its revoked ones refused, hosts looked up over HTTPS. All of it is made when first needed.
 */
public final class Http {
    private static final String TAG = "GmsHttp";
    private static final int TIMEOUT = 30000;
    private static final long DAY = 24 * 60 * 60 * 1000;

    private static Context context;
    private static OkHttpClient client;
    private static Dns dns;
    private static DnsFallback fallback;
    private static long updated = -DAY;

    private Http() {
    }

    /** Whether the network's own DNS server may be asked when none over HTTPS can be reached. Asked each time it matters. */
    public interface DnsFallback {
        boolean allowed();
    }

    /** What came back, whole. */
    public static final class Answer {
        public final int code;
        /** (HTTP/2 and 3 have only the code.) */
        public final String message;
        public final byte[] body;
        private final Response response;

        Answer(Response response) throws IOException {
            this.response = response;
            code = response.code();
            message = response.message().length() > 0 ? response.message() : code == 200 ? "OK" : "HTTP " + code;
            body = response.body().bytes();
        }

        /** In whatever case the server writes the name; null if there is none. */
        public String header(String name) {
            return response.header(name);
        }
    }

    /** To be called when the process starts. */
    public static void init(Context application, DnsFallback dnsFallback) {
        context = application;
        fallback = dnsFallback;
    }

    private static synchronized OkHttpClient client() throws IOException {
        if (client == null) {
            try {
                OkHttpClient plain = ModernOkHttp.builder().connectTimeout(TIMEOUT, TimeUnit.MILLISECONDS)
                        .readTimeout(TIMEOUT, TimeUnit.MILLISECONDS).writeTimeout(TIMEOUT, TimeUnit.MILLISECONDS).build();
                // (Google's first, as it is Google who is asked for next: nobody else learns anything. The others only
                // where that cannot be reached, and the network's own server last, unless the user does not want that.)
                SecureDns.Builder secure = new SecureDns.Builder().client(plain)
                        .service("https://dns.google/dns-query", "8.8.8.8", "8.8.4.4")
                        .service("https://cloudflare-dns.com/dns-query", "1.1.1.1", "1.0.0.1")
                        .service("https://dns.quad9.net/dns-query", "9.9.9.9", "149.112.112.112");
                if (fallback != null) {
                    secure.fallback(new SecureDns.Fallback() {
                        @Override
                        public boolean allowed() {
                            return fallback.allowed();
                        }
                    });
                }
                dns = secure.build();
                // (In the one native library with Conscrypt.)
                Http3.install("conscrypt_gmscore_jni");
                client = plain.newBuilder().dns(dns).protocols(Arrays.asList(Protocol.HTTP_3, Protocol.HTTP_2, Protocol.HTTP_1_1)).build();
            } catch (GeneralSecurityException e) {
                IOException failed = new IOException("No TLS");
                failed.initCause(e);
                throw failed;
            }
        }
        long now = SystemClock.elapsedRealtime();
        if (context != null && now - updated >= DAY) {
            updated = now;
            File folder = new File(context.getFilesDir(), "revoked");
            folder.mkdirs();
            // (A few MB for those of servers: not where they may cost money.)
            if (unmetered()) ModernTls.updateRevokedWithServers(folder);
            else ModernTls.updateRevoked(folder);
        }
        return client;
    }

    private static boolean unmetered() {
        NetworkInfo network = ((ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE)).getActiveNetworkInfo();
        return network != null && (network.getType() == ConnectivityManager.TYPE_WIFI || network.getType() == 9 /* Ethernet */);
    }

    /** @param body null for a request without one */
    public static Answer request(String method, String url, Map<String, String> headers, byte[] body) throws IOException {
        Request.Builder request = new Request.Builder().url(url).method(method, body == null ? null : RequestBody.create(body, null));
        String agent = System.getProperty("http.agent");
        if (agent != null) request.header("User-Agent", agent);
        for (Map.Entry<String, String> header : headers.entrySet()) request.header(header.getKey(), header.getValue());
        Response response = client().newCall(request.build()).execute();
        try {
            Log.d(TAG, response.request().url().host() + ": " + response.code() + " " + response.protocol());
            return new Answer(response);
        } finally {
            response.close();
        }
    }

    /** A TLS connection for something other than HTTP, with the host's certificate checked. */
    public static SSLSocket connect(String host, int port) throws IOException {
        client();
        IOException failed = null;
        for (InetAddress address : dns.lookup(host)) {
            Socket socket = new Socket();
            try {
                socket.connect(new InetSocketAddress(address, port), TIMEOUT);
                socket.setSoTimeout(TIMEOUT);
                SSLSocket secure = (SSLSocket) ModernTls.socketFactory().createSocket(socket, host, port, true);
                secure.startHandshake();
                if (!OkHostnameVerifier.INSTANCE.verify(host, secure.getSession())) throw new SSLPeerUnverifiedException("Not " + host);
                secure.setSoTimeout(0);
                return secure;
            } catch (IOException e) {
                failed = e;
            } catch (GeneralSecurityException e) {
                failed = new IOException("No TLS");
                failed.initCause(e);
            }
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
        throw failed != null ? failed : new IOException("No address for " + host);
    }

    /** The same check of certificates for whoever else connects, with the roots only read when there is one to check. */
    public static X509TrustManager trust() {
        return new X509TrustManager() {
            private X509TrustManager get() throws CertificateException {
                try {
                    return ModernTls.trustManager();
                } catch (GeneralSecurityException e) {
                    throw new CertificateException(e.toString());
                }
            }

            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
                get().checkClientTrusted(chain, authType);
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
                get().checkServerTrusted(chain, authType);
            }

            @Override
            public X509Certificate[] getAcceptedIssuers() {
                try {
                    return get().getAcceptedIssuers();
                } catch (CertificateException e) {
                    return new X509Certificate[0];
                }
            }
        };
    }
}
