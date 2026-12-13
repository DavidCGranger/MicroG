/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gms.common;

import android.annotation.SuppressLint;
import android.content.ContentValues;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.ConfigurationInfo;
import android.content.res.Configuration;
import android.database.sqlite.SQLiteDatabase;
import android.opengl.GLES10;
import android.os.Build;
import android.util.Base64;
import android.util.DisplayMetrics;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UnsupportedEncodingException;
import java.lang.reflect.Array;
import java.net.URL;
import java.nio.charset.Charset;
import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.concurrent.atomic.AtomicReferenceFieldUpdater;
import java.util.concurrent.locks.LockSupport;

/**
 * What Android 1.5 to 2.2 lack of 1.6 to 2.3, for all of the app's classes: the build (buildSrc's
 * org.microg.gradle.Froyo) puts these in place of the calls and fields they are named after. The
 * newer ones are only named in the classes Api4 to Api9, as Android 1.5 cannot load a class that does.
 */
@SuppressLint("NewApi")
@SuppressWarnings({"unused", "deprecation"})
public final class Froyo {
    private static final int SDK = Integer.parseInt(Build.VERSION.SDK);
    private static final boolean OLD = SDK < 9;
    private static final String UNKNOWN = "unknown";

    private Froyo() {
    }

    private static Object copy(Object from, int start, int end, Class<?> type) {
        int length = Array.getLength(from);
        if (start > end) throw new IllegalArgumentException(start + " > " + end);
        if (start < 0 || start > length) throw new ArrayIndexOutOfBoundsException(start);
        Object to = Array.newInstance(type, end - start);
        System.arraycopy(from, start, to, 0, Math.min(length, end) - start);
        return to;
    }

    private static void checkLength(int length) {
        if (length < 0) throw new NegativeArraySizeException(String.valueOf(length));
    }

    public static byte[] copyOf(byte[] from, int length) {
        checkLength(length);
        return (byte[]) copy(from, 0, length, byte.class);
    }

    public static char[] copyOf(char[] from, int length) {
        checkLength(length);
        return (char[]) copy(from, 0, length, char.class);
    }

    public static int[] copyOf(int[] from, int length) {
        checkLength(length);
        return (int[]) copy(from, 0, length, int.class);
    }

    public static long[] copyOf(long[] from, int length) {
        checkLength(length);
        return (long[]) copy(from, 0, length, long.class);
    }

    public static Object[] copyOf(Object[] from, int length) {
        return copyOf(from, length, from.getClass());
    }

    public static Object[] copyOf(Object[] from, int length, Class<?> type) {
        checkLength(length);
        return (Object[]) copy(from, 0, length, type.getComponentType());
    }

    public static byte[] copyOfRange(byte[] from, int start, int end) {
        return (byte[]) copy(from, start, end, byte.class);
    }

    public static Object[] copyOfRange(Object[] from, int start, int end) {
        return (Object[]) copy(from, start, end, from.getClass().getComponentType());
    }

    public static boolean isEmpty(String string) {
        return string.length() == 0;
    }

    public static byte[] getBytes(String string, Charset charset) {
        try {
            return string.getBytes(charset.name());
        } catch (UnsupportedEncodingException e) {
            throw new IllegalArgumentException(e);
        }
    }

    public static Locale ROOT() {
        return OLD ? new Locale("", "", "") : Api9.ROOT();
    }

    public static String SERIAL() {
        return OLD ? UNKNOWN : Api9.SERIAL();
    }

    public static void apply(SharedPreferences.Editor editor) {
        if (OLD) {
            editor.commit();
        } else {
            Api9.apply(editor);
        }
    }

    public static void park(Object blocker) {
        if (OLD) {
            LockSupport.park();
        } else {
            Api9.park(blocker);
        }
    }

    public static void parkNanos(Object blocker, long nanos) {
        if (OLD) {
            LockSupport.parkNanos(nanos);
        } else {
            Api9.parkNanos(blocker, nanos);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void lazySet(AtomicReferenceFieldUpdater updater, Object object, Object value) {
        if (OLD) {
            updater.set(object, value);
        } else {
            Api9.lazySet(updater, object, value);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void lazySet(AtomicReferenceArray array, int index, Object value) {
        if (OLD) {
            array.set(index, value);
        } else {
            Api9.lazySet(array, index, value);
        }
    }

    public static int SDK_INT() {
        return SDK;
    }

    public static Integer sdkVersion() {
        return SDK;
    }

    public static String CODENAME() {
        return SDK < 4 ? "REL" : Api4.CODENAME();
    }

    public static String CPU_ABI() {
        return SDK < 4 ? "armeabi" : Api4.CPU_ABI();
    }

    public static String MANUFACTURER() {
        return SDK < 4 ? UNKNOWN : Api4.MANUFACTURER();
    }

    public static String CPU_ABI2() {
        return SDK < 8 ? UNKNOWN : Api8.CPU_ABI2();
    }

    public static String BOOTLOADER() {
        return SDK < 8 ? UNKNOWN : Api8.BOOTLOADER();
    }

    public static String HARDWARE() {
        return SDK < 8 ? UNKNOWN : Api8.HARDWARE();
    }

    public static String RADIO() {
        return SDK < 8 ? UNKNOWN : Api8.RADIO();
    }

    public static int targetSdkVersion(ApplicationInfo info) {
        return SDK < 4 ? SDK : Api4.targetSdkVersion(info);
    }

    public static int reqGlEsVersion(ConfigurationInfo info) {
        return SDK < 4 ? 0x10000 : Api4.reqGlEsVersion(info);
    }

    public static int screenLayout(Configuration configuration) {
        return SDK < 4 ? 2 /* SCREENLAYOUT_SIZE_NORMAL */ : Api4.screenLayout(configuration);
    }

    public static int densityDpi(DisplayMetrics metrics) {
        return SDK < 4 ? Math.round(metrics.density * 160) : Api4.densityDpi(metrics);
    }

    /** Null before Android 1.6. */
    public static String glGetString(int name) {
        return SDK < 4 ? null : Api4.glGetString(name);
    }

    /** Nothing before Android 1.6, where only the component narrows an intent down. */
    public static Intent setPackage(Intent intent, String name) {
        return SDK < 4 ? intent : Api4.setPackage(intent, name);
    }

    public static long insertWithOnConflict(SQLiteDatabase database, String table, String nullColumn, ContentValues values, int conflict) {
        if (SDK >= 8) return Api8.insertWithOnConflict(database, table, nullColumn, values, conflict);
        if (conflict != 5 /* CONFLICT_REPLACE */) throw new UnsupportedOperationException("Conflict " + conflict);
        return database.replace(table, nullColumn, values);
    }

    private static final String BASE64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";

    public static String encodeToString(byte[] data, int flags) {
        if (SDK >= 8) return Api8.encodeToString(data, flags);
        boolean padding = (flags & 1) == 0, wrap = (flags & 2) == 0, urlSafe = (flags & 8) != 0;
        String end = (flags & 4) == 0 ? "\n" : "\r\n";
        StringBuilder out = new StringBuilder(data.length * 4 / 3 + 4);
        for (int i = 0; i < data.length; i += 3) {
            if (wrap && i > 0 && i % 57 == 0) out.append(end);
            int left = data.length - i;
            int bits = (data[i] & 255) << 16 | (left > 1 ? (data[i + 1] & 255) << 8 : 0) | (left > 2 ? data[i + 2] & 255 : 0);
            for (int j = 0; j < 4; j++) {
                char c = BASE64.charAt(bits >> 18 - 6 * j & 63);
                if (urlSafe) c = c == '+' ? '-' : c == '/' ? '_' : c;
                if (j <= left) out.append(c);
                else if (padding) out.append('=');
            }
        }
        if (wrap && data.length > 0) out.append(end);
        return out.toString();
    }

    public static byte[] decode(String text, int flags) {
        if (SDK >= 8) return Api8.decode(text, flags);
        ByteArrayOutputStream out = new ByteArrayOutputStream(text.length() * 3 / 4);
        boolean urlSafe = (flags & 8) != 0;
        int bits = 0, count = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '=') break;
            if (c <= ' ') continue;
            if (urlSafe) c = c == '-' ? '+' : c == '_' ? '/' : c;
            int value = BASE64.indexOf(c);
            if (value < 0) throw new IllegalArgumentException("bad base-64");
            bits = bits << 6 | value;
            count += 6;
            if (count >= 8) out.write(bits >> (count -= 8));
        }
        return out.toByteArray();
    }

    private static final class Api4 {
        static String CODENAME() {
            return Build.VERSION.CODENAME;
        }

        static String CPU_ABI() {
            return Build.CPU_ABI;
        }

        static String MANUFACTURER() {
            return Build.MANUFACTURER;
        }

        static int targetSdkVersion(ApplicationInfo info) {
            return info.targetSdkVersion;
        }

        static int reqGlEsVersion(ConfigurationInfo info) {
            return info.reqGlEsVersion;
        }

        static int screenLayout(Configuration configuration) {
            return configuration.screenLayout;
        }

        static int densityDpi(DisplayMetrics metrics) {
            return metrics.densityDpi;
        }

        static String glGetString(int name) {
            return GLES10.glGetString(name);
        }

        static Intent setPackage(Intent intent, String name) {
            return intent.setPackage(name);
        }
    }

    private static final class Api8 {
        static String CPU_ABI2() {
            return Build.CPU_ABI2;
        }

        static String BOOTLOADER() {
            return Build.BOOTLOADER;
        }

        static String HARDWARE() {
            return Build.HARDWARE;
        }

        static String RADIO() {
            return Build.RADIO;
        }

        static long insertWithOnConflict(SQLiteDatabase database, String table, String nullColumn, ContentValues values, int conflict) {
            return database.insertWithOnConflict(table, nullColumn, values, conflict);
        }

        static String encodeToString(byte[] data, int flags) {
            return Base64.encodeToString(data, flags);
        }

        static byte[] decode(String text, int flags) {
            return Base64.decode(text, flags);
        }
    }

    private static final class Api9 {
        static Locale ROOT() {
            return Locale.ROOT;
        }

        static String SERIAL() {
            return Build.SERIAL;
        }

        static void apply(SharedPreferences.Editor editor) {
            editor.apply();
        }

        static void park(Object blocker) {
            LockSupport.park(blocker);
        }

        static void parkNanos(Object blocker, long nanos) {
            LockSupport.parkNanos(blocker, nanos);
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        static void lazySet(AtomicReferenceFieldUpdater updater, Object object, Object value) {
            updater.lazySet(object, value);
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        static void lazySet(AtomicReferenceArray array, int index, Object value) {
            array.lazySet(index, value);
        }
    }

    public static Set<Object> newSetFromMap(final Map<Object, Boolean> map) {
        return new AbstractSet<Object>() {
            @Override
            public boolean add(Object object) {
                return map.put(object, Boolean.TRUE) == null;
            }

            @Override
            public boolean contains(Object object) {
                return map.containsKey(object);
            }

            @Override
            public boolean remove(Object object) {
                return map.remove(object) != null;
            }

            @Override
            public void clear() {
                map.clear();
            }

            @Override
            public Iterator<Object> iterator() {
                return map.keySet().iterator();
            }

            @Override
            public int size() {
                return map.size();
            }
        };
    }

    /** java.util.ServiceLoader. */
    public static final class Services implements Iterable<Object> {
        private final List<Object> services = new ArrayList<>();

        private Services() {
        }

        public static Services load(Class<?> service, ClassLoader loader) {
            Services result = new Services();
            try {
                Enumeration<URL> files = loader.getResources("META-INF/services/" + service.getName());
                while (files.hasMoreElements()) {
                    InputStream input = files.nextElement().openStream();
                    try {
                        BufferedReader reader = new BufferedReader(new InputStreamReader(input, "UTF-8"));
                        for (String line; (line = reader.readLine()) != null; ) {
                            int comment = line.indexOf('#');
                            String name = (comment < 0 ? line : line.substring(0, comment)).trim();
                            if (name.length() > 0) result.services.add(Class.forName(name, true, loader).newInstance());
                        }
                    } finally {
                        input.close();
                    }
                }
            } catch (IOException | ClassNotFoundException | IllegalAccessException | InstantiationException e) {
                throw new IllegalStateException(service.getName(), e);
            }
            return result;
        }

        @Override
        public Iterator<Object> iterator() {
            return services.iterator();
        }
    }
}
