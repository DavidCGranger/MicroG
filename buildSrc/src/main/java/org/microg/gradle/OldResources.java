/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gradle;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Compiled resources (resources.arsc, binary XML) as Android 1.5 can read them:
 * <ul>
 * <li>Their texts as UTF-16: aapt2 writes them as UTF-8, over which the package manager crashes when
 * installing the app.
 * <li>Resources for a screen density without the version aapt2 gives them, Android 1.6 on: there would
 * be none for 1.5, not even the app's icon, though it knows densities.
 * </ul>
 */
public final class OldResources {
    private static final int STRING_POOL = 0x0001, TABLE = 0x0002, XML = 0x0003, PACKAGE = 0x0200, TYPE = 0x0201;
    private static final int UTF8 = 0x100;

    private OldResources() {
    }

    /** Every resource package (.ap_) in a folder, in place. */
    public static void convertAll(File folder) throws IOException {
        File[] files = folder.listFiles();
        if (files == null) return;
        for (File file : files) {
            if (file.isDirectory()) convertAll(file);
            else if (file.getName().endsWith(".ap_")) convert(file);
        }
    }

    private static void convert(File file) throws IOException {
        File converted = new File(file.getPath() + ".old");
        try (ZipFile in = new ZipFile(file); ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(converted.toPath()))) {
            for (ZipEntry entry : Collections.list(in.entries())) {
                byte[] data;
                try (InputStream input = in.getInputStream(entry)) {
                    data = input.readAllBytes();
                }
                if (entry.getName().equals("resources.arsc") || entry.getName().endsWith(".xml")) data = document(data);
                ZipEntry written = new ZipEntry(entry.getName());
                written.setTime(entry.getTime());
                written.setMethod(entry.getMethod());
                if (entry.getMethod() == ZipEntry.STORED) {
                    CRC32 crc = new CRC32();
                    crc.update(data);
                    written.setCrc(crc.getValue());
                    written.setSize(data.length);
                }
                out.putNextEntry(written);
                out.write(data);
                out.closeEntry();
            }
        }
        Files.move(converted.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    /** A table or an XML document; anything else (a raw XML file) as it is. */
    private static byte[] document(byte[] data) throws IOException {
        if (data.length < 8) return data;
        ByteBuffer in = little(data);
        int type = in.getShort(0);
        return (type == TABLE || type == XML) && in.getInt(4) == data.length ? container(data) : data;
    }

    /** A chunk of chunks, its string pools converted and its sizes and offsets set anew. */
    private static byte[] container(byte[] data) throws IOException {
        ByteBuffer in = little(data);
        int header = in.getShort(2);
        byte[] head = slice(data, 0, header);
        boolean isPackage = in.getShort(0) == PACKAGE;
        // A package names where its pools of type and key names are.
        int types = isPackage ? in.getInt(268) : 0, keys = isPackage ? in.getInt(276) : 0;
        ByteArrayOutputStream body = new ByteArrayOutputStream(data.length * 2);
        for (int at = header; at < data.length; ) {
            int size = in.getInt(at + 4);
            byte[] chunk = slice(data, at, size);
            if (isPackage && at == types) little(head).putInt(268, header + body.size());
            if (isPackage && at == keys) little(head).putInt(276, header + body.size());
            int type = in.getShort(at);
            if (type == TYPE) dropImpliedVersion(chunk);
            body.write(type == STRING_POOL ? pool(chunk) : type == PACKAGE ? container(chunk) : chunk);
            at += size;
        }
        little(head).putInt(4, header + body.size());
        ByteArrayOutputStream out = new ByteArrayOutputStream(header + body.size());
        out.write(head);
        body.writeTo(out);
        return out.toByteArray();
    }

    /** In a chunk with the resources of one type for one configuration. */
    private static void dropImpliedVersion(byte[] type) {
        ByteBuffer in = little(type);
        int config = 20, size = in.getInt(config);
        int density = in.getShort(config + 14) & 0xffff;
        // (0xfffe and 0xffff are anydpi and nodpi, which 1.5 does not know.)
        if (in.getShort(config + 24) != 4 || density == 0 || density >= 0xfffe) return;
        // What follows, such as the screen's size, 1.5 would ignore.
        for (int at = config + 28; at < config + size; at++) {
            if (type[at] != 0) return;
        }
        in.putShort(config + 24, (short) 0);
    }

    private static byte[] pool(byte[] data) throws IOException {
        ByteBuffer in = little(data);
        int header = in.getShort(2), strings = in.getInt(8), styles = in.getInt(12), flags = in.getInt(16);
        int stringsAt = in.getInt(20), stylesAt = in.getInt(24);
        if ((flags & UTF8) == 0) return data;
        ByteArrayOutputStream texts = new ByteArrayOutputStream(data.length * 2);
        int[] offsets = new int[strings];
        for (int i = 0; i < strings; i++) {
            int at = stringsAt + in.getInt(header + 4 * i);
            at += data[at] < 0 ? 2 : 1; // (its length in UTF-16)
            int length = data[at++] & 0xff;
            if (length >= 0x80) length = (length & 0x7f) << 8 | data[at++] & 0xff;
            byte[] text = new String(data, at, length, StandardCharsets.UTF_8).getBytes(StandardCharsets.UTF_16LE);
            offsets[i] = texts.size();
            int units = text.length / 2;
            if (units >= 0x8000) unit(texts, 0x8000 | units >> 16);
            unit(texts, units);
            texts.write(text);
            unit(texts, 0);
        }
        while (texts.size() % 4 != 0) texts.write(0);

        int tables = header + 4 * (strings + styles);
        int spans = styles == 0 ? 0 : data.length - stylesAt;
        ByteBuffer out = little(new byte[tables + texts.size() + spans]);
        out.put(data, 0, header);
        out.putInt(4, out.capacity()).putInt(16, flags & ~UTF8);
        out.putInt(20, tables).putInt(24, styles == 0 ? 0 : tables + texts.size());
        for (int offset : offsets) out.putInt(offset);
        out.put(data, header + 4 * strings, 4 * styles);
        out.put(texts.toByteArray());
        if (spans > 0) out.put(data, stylesAt, spans);
        return out.array();
    }

    private static void unit(OutputStream out, int value) throws IOException {
        out.write(value);
        out.write(value >> 8);
    }

    private static byte[] slice(byte[] data, int from, int size) {
        return java.util.Arrays.copyOfRange(data, from, from + size);
    }

    private static ByteBuffer little(byte[] data) {
        return ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
    }
}
