/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gms.auth.login;

import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Signing in on another device, for one whose WebView cannot show Google's page: this device waits
 * for the sign-in's token at an address in the local network, the other one (this app there, or
 * the page served here in a computer's browser: res/raw/sign_in.html) sends it.
 * <p>
 * The connection is plain HTTP, so the token is encrypted and authenticated with a code only shown
 * on the screen: a random nonce, the token XORed with HMAC-SHA-256 in counter mode, and
 * the HMAC-SHA-256 of both, in hex. sign_in.html does the same.
 */
class SignInTransfer implements Closeable {
    private static final String TAG = "GmsAuthTransfer";
    /** Without the ones easily taken for another (I, O, 0, 1). */
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 12;
    private static final int NONCE_LENGTH = 16;
    private static final int TAG_LENGTH = 32;
    private static final int MAX_REQUEST = 16 * 1024;
    private static final int PORT = 8080;
    private static final int TIMEOUT = 10000;

    interface Listener {
        /** The token has arrived; not on the main thread. */
        void onToken(String token);
    }

    private final ServerSocket server;
    private final String code = newCode();
    private final byte[] page;
    private final Listener listener;
    private final AtomicBoolean done = new AtomicBoolean();

    /** Starts waiting; page is what a browser gets to see. */
    SignInTransfer(byte[] page, Listener listener) throws IOException {
        this.page = page;
        this.listener = listener;
        ServerSocket socket;
        try {
            socket = new ServerSocket(PORT);
        } catch (IOException e) {
            socket = new ServerSocket(0);
        }
        server = socket;
        new Thread(this::serve, TAG).start();
    }

    /**
     * Address and port in the local network, null without one; not for the main thread. It is the
     * one a connection to Google has: listing the network interfaces never returned on an
     * Android 2.2.
     */
    String getAddress() {
        Socket socket = new Socket();
        try {
            socket.connect(new InetSocketAddress("android.clients.google.com", 443), TIMEOUT);
            InetAddress address = socket.getLocalAddress();
            if (address instanceof Inet4Address && address.isSiteLocalAddress()) {
                return address.getHostAddress() + ":" + server.getLocalPort();
            }
            Log.w(TAG, "Not a local network: " + address);
        } catch (Exception e) {
            Log.w(TAG, e);
        } finally {
            closeQuietly(socket);
        }
        return null;
    }

    /** The code in groups of four. */
    String getCode() {
        return code.substring(0, 4) + "-" + code.substring(4, 8) + "-" + code.substring(8);
    }

    @Override
    public void close() {
        try {
            server.close();
        } catch (IOException e) {
            Log.w(TAG, e);
        }
    }

    private void serve() {
        while (!server.isClosed()) {
            try {
                Socket client = server.accept();
                // (Each on its own: browsers also open connections they send nothing on.)
                new Thread(() -> serve(client), TAG).start();
            } catch (IOException e) {
                if (!server.isClosed()) Log.w(TAG, e);
            }
        }
    }

    private void serve(Socket client) {
        String token = null;
        try {
            client.setSoTimeout(TIMEOUT);
            token = answer(client);
        } catch (Exception e) {
            Log.w(TAG, "Request failed: " + e);
        } finally {
            closeQuietly(client);
        }
        if (token != null && !done.getAndSet(true)) {
            close();
            listener.onToken(token);
        }
    }

    private static void closeQuietly(Socket socket) {
        try {
            socket.close();
        } catch (IOException e) {
            Log.w(TAG, e);
        }
    }

    /** Answers one request; the token if it brought one. */
    private String answer(Socket client) throws IOException {
        InputStream in = client.getInputStream();
        String head = readHead(in);
        OutputStream out = client.getOutputStream();
        if (!head.startsWith("POST ")) {
            boolean root = head.startsWith("GET / ");
            respond(out, root ? "200 OK" : "404 Not Found", "text/html", root ? page : new byte[0]);
            return null;
        }
        int length = 0;
        for (String line : head.split("\r\n")) {
            if (line.toLowerCase(Locale.US).startsWith("content-length:")) {
                length = Integer.parseInt(line.substring(15).trim());
            }
        }
        if (length <= 0 || length > MAX_REQUEST) throw new IOException("Length " + length);
        byte[] body = new byte[length];
        for (int read = 0, n; read < length; read += n) {
            n = in.read(body, read, length - read);
            if (n < 0) throw new IOException("Incomplete request");
        }
        String token = open(code, new String(body, "US-ASCII").trim());
        respond(out, token != null ? "200 OK" : "403 Forbidden", "text/plain", new byte[0]);
        return token;
    }

    private static String readHead(InputStream in) throws IOException {
        ByteArrayOutputStream head = new ByteArrayOutputStream();
        int ends = 0;
        while (ends < 4) {
            int b = in.read();
            if (b < 0 || head.size() > MAX_REQUEST) throw new IOException("Incomplete request");
            head.write(b);
            ends = b == (ends % 2 == 0 ? '\r' : '\n') ? ends + 1 : b == '\r' ? 1 : 0;
        }
        return head.toString("US-ASCII");
    }

    private static void respond(OutputStream out, String status, String type, byte[] body) throws IOException {
        out.write(("HTTP/1.1 " + status + "\r\nContent-Type: " + type + "; charset=utf-8\r\nContent-Length: " + body.length
                + "\r\nCache-Control: no-store\r\nX-Frame-Options: DENY\r\nConnection: close\r\n\r\n").getBytes("US-ASCII"));
        out.write(body);
        out.flush();
    }

    /**
     * Sends the token to the device waiting at address ("192.168.1.2:8080"); false if the code is
     * not the one it shows. (A socket: HttpURLConnection refuses plain HTTP on Android 9 on.)
     */
    static boolean send(String address, String code, String token) throws IOException {
        String host = address.trim().replaceFirst("^https?://", "").replaceFirst("/.*$", "");
        int colon = host.indexOf(':');
        int port = PORT;
        if (colon >= 0) {
            try {
                port = Integer.parseInt(host.substring(colon + 1));
            } catch (NumberFormatException e) {
                throw new IOException("Not an address: " + address);
            }
            host = host.substring(0, colon);
        }
        InetAddress target = InetAddress.getByName(host);
        if (port < 1 || port > 65535 || !target.isSiteLocalAddress()) throw new IOException("Not in the local network: " + address);
        byte[] body = seal(code, token).getBytes("US-ASCII");
        Socket socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(target, port), TIMEOUT);
            socket.setSoTimeout(TIMEOUT);
            OutputStream out = socket.getOutputStream();
            out.write(("POST / HTTP/1.1\r\nHost: " + host + "\r\nContent-Type: text/plain\r\nContent-Length: " + body.length
                    + "\r\nConnection: close\r\n\r\n").getBytes("US-ASCII"));
            out.write(body);
            out.flush();
            String head = readHead(socket.getInputStream());
            if (head.startsWith("HTTP/1.1 403 ")) return false;
            if (!head.startsWith("HTTP/1.1 200 ")) throw new IOException("Not answered");
            return true;
        } finally {
            socket.close();
        }
    }

    private static String newCode() {
        SecureRandom random = new SecureRandom();
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < CODE_LENGTH; i++) code.append(CODE_CHARS.charAt(random.nextInt(CODE_CHARS.length())));
        return code.toString();
    }

    static String seal(String code, String token) throws IOException {
        byte[] nonce = new byte[NONCE_LENGTH];
        new SecureRandom().nextBytes(nonce);
        byte[] text = token.getBytes("UTF-8");
        byte[] sealed = new byte[NONCE_LENGTH + text.length + TAG_LENGTH];
        System.arraycopy(nonce, 0, sealed, 0, NONCE_LENGTH);
        System.arraycopy(crypt(code, nonce, text), 0, sealed, NONCE_LENGTH, text.length);
        System.arraycopy(tag(code, sealed), 0, sealed, NONCE_LENGTH + text.length, TAG_LENGTH);
        StringBuilder hex = new StringBuilder();
        for (byte b : sealed) hex.append(Character.forDigit(b >> 4 & 15, 16)).append(Character.forDigit(b & 15, 16));
        return hex.toString();
    }

    /** The token; null if it was not sealed with that code. */
    static String open(String code, String hex) throws IOException {
        int length = hex.length() / 2 - NONCE_LENGTH - TAG_LENGTH;
        if (length <= 0 || hex.length() % 2 != 0) return null;
        byte[] sealed = new byte[hex.length() / 2];
        for (int i = 0; i < sealed.length; i++) {
            int high = Character.digit(hex.charAt(2 * i), 16), low = Character.digit(hex.charAt(2 * i + 1), 16);
            if (high < 0 || low < 0) return null;
            sealed[i] = (byte) (high << 4 | low);
        }
        byte[] tag = new byte[TAG_LENGTH];
        System.arraycopy(sealed, sealed.length - TAG_LENGTH, tag, 0, TAG_LENGTH);
        if (!MessageDigest.isEqual(tag, tag(code, sealed))) return null;
        byte[] nonce = new byte[NONCE_LENGTH];
        System.arraycopy(sealed, 0, nonce, 0, NONCE_LENGTH);
        byte[] text = new byte[length];
        System.arraycopy(sealed, NONCE_LENGTH, text, 0, length);
        return new String(crypt(code, nonce, text), "UTF-8");
    }

    /** The authentication of everything in sealed before its last TAG_LENGTH bytes. */
    private static byte[] tag(String code, byte[] sealed) throws IOException {
        Mac mac = hmac(hmac(key(code)).doFinal("authenticate".getBytes("US-ASCII")));
        mac.update(sealed, 0, sealed.length - TAG_LENGTH);
        return mac.doFinal();
    }

    private static byte[] crypt(String code, byte[] nonce, byte[] text) throws IOException {
        Mac mac = hmac(hmac(key(code)).doFinal("encrypt".getBytes("US-ASCII")));
        byte[] result = new byte[text.length];
        byte[] block = null;
        for (int i = 0; i < text.length; i++) {
            if (i % 32 == 0) {
                mac.update(nonce);
                mac.update(new byte[]{(byte) (i / 32 >> 8), (byte) (i / 32)});
                block = mac.doFinal();
            }
            result[i] = (byte) (text[i] ^ block[i % 32]);
        }
        return result;
    }

    /** The code as it was made, however it was typed. */
    private static byte[] key(String code) throws IOException {
        byte[] key = code.toUpperCase(Locale.US).replaceAll("[^A-Z0-9]", "").getBytes("US-ASCII");
        return key.length == 0 ? new byte[1] : key;
    }

    private static Mac hmac(byte[] key) throws IOException {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac;
        } catch (GeneralSecurityException e) {
            throw new IOException(e.toString());
        }
    }
}
