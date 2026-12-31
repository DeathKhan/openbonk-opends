// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Loads the lower-panel frames from the player's expansion before Unity publishes its live UI textures. */
final class OpenDsPanelTextures {
    static final String MENUS = "assets/bin/Data/sharedassets1.assets";
    static final String MAP = "assets/bin/Data/sharedassets2.assets";
    private static final String[] WINDOW_NAMES = {"BorderOnly", "MyButton", "MyButtonNew", "BorderWindow", "MyButtonOverlay"};
    private static final String[] MAP_NAMES = {"MinimapBorder"};
    private static final int HEADER = 48, MAX_METADATA = 4 * 1024 * 1024;

    static void load(Context context, BiConsumer<String, Bitmap> sink) {
        try {
            String name = context.getPackageName();
            File dir = context.getObbDir();
            if (dir == null) return;
            int version = context.getPackageManager().getPackageInfo(name, 0).versionCode;
            try (ZipFile zip = new ZipFile(new File(dir, "main." + version + "." + name + ".obb"))) {
                deliver(read(zip, MENUS, WINDOW_NAMES), sink);
                deliver(read(zip, MAP, MAP_NAMES), sink);
            }
        } catch (IOException | PackageManager.NameNotFoundException | SecurityException | BufferUnderflowException e) {
            // Other game-data layouts still receive their live textures from Unity.
        }
    }

    private static void deliver(Map<String, byte[]> found, BiConsumer<String, Bitmap> sink) {
        for (Map.Entry<String, byte[]> entry : found.entrySet()) {
            int side = side(entry.getKey());
            int[] pixels = OpenDsNative.decodePanelTexture(entry.getValue(), side);
            if (pixels != null) sink.accept(entry.getKey(), Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888));
        }
    }

    private static int side(String name) {
        switch (name) {
            case "MyButtonNew": return 32;
            case "MinimapBorder": return 256;
            case "BorderOnly": case "MyButton": case "BorderWindow": case "MyButtonOverlay": return 64;
            default: return 0;
        }
    }

    static Map<String, byte[]> read(ZipFile zip, String asset, String... names) throws IOException {
        Map<String, byte[]> found = new HashMap<>();
        ZipEntry first = zip.getEntry(asset);
        long chunk = 0;
        if (first == null) {
            first = zip.getEntry(asset + ".split0");
            if (first == null || first.getSize() < HEADER) return found;
            chunk = first.getSize();
        }
        ByteBuffer header = ByteBuffer.wrap(range(zip, asset, first, chunk, 0, HEADER));
        // Unity 2023 SerializedFile v22, little-endian objects, stripped type trees.
        if (header.getInt(8) != 22 || header.get(16) != 0) return found;
        int length = header.getInt(20);
        long fileSize = header.getLong(24), data = header.getLong(32);
        if (length <= 0 || length > MAX_METADATA || data < HEADER + length || data > fileSize) return found;
        ByteBuffer meta = ByteBuffer.wrap(range(zip, asset, first, chunk, HEADER, length)).order(ByteOrder.LITTLE_ENDIAN);
        while (meta.get() != 0) { /* Unity version string */ }
        meta.getInt();
        if (meta.get() != 0) return found;
        int types = meta.getInt();
        if (types < 1 || types > meta.remaining() / 23) return found;
        boolean[] textures = new boolean[types];
        for (int i = 0; i < types; i++) {
            int cls = meta.getInt();
            textures[i] = cls == 28; // Texture2D
            int skip = 3 + 16 + (cls == 114 ? 16 : 0);
            if (skip > meta.remaining()) return found;
            meta.position(meta.position() + skip);
        }
        int objects = meta.getInt();
        int padding = (-meta.position()) & 3;
        if (objects < 0 || padding > meta.remaining() || objects > (meta.remaining() - padding) / 24) return found;
        meta.position(meta.position() + padding);
        for (int i = 0; i < objects; i++) {
            meta.getLong(); // local object identifier
            long offset = meta.getLong();
            int size = meta.getInt(), type = meta.getInt();
            if (type < 0 || type >= types || !textures[type] || offset < 0 || size < 112 ||
                    offset > fileSize - data - size) continue;
            boolean possible = false;
            for (String name : names) {
                int side = side(name);
                // Stripped Unity Texture2D with inline ETC2 data and empty stream path.
                int fields = (name.length() + 7) & ~3;
                if (side > 0 && !found.containsKey(name) && size == fields + 108 + side * side) possible = true;
            }
            if (!possible) continue;
            long start = data + offset;
            ByteBuffer t = ByteBuffer.wrap(range(zip, asset, first, chunk, start, 112)).order(ByteOrder.LITTLE_ENDIAN);
            int nameLength = t.getInt();
            if (nameLength < 1 || nameLength > 16) continue;
            String name = new String(t.array(), 4, nameLength, StandardCharsets.US_ASCII);
            int side = side(name), fields = (nameLength + 7) & ~3, bytes = side * side;
            if (side == 0 || !java.util.Arrays.asList(names).contains(name) || found.containsKey(name) ||
                    size != fields + 108 + bytes || t.getInt(fields + 4) != side || t.getInt(fields + 8) != side ||
                    t.getInt(fields + 12) != bytes || t.getInt(fields + 20) != 47 || t.getInt(fields + 24) != 1 ||
                    t.getInt(fields + 88) != bytes) continue;
            found.put(name, range(zip, asset, first, chunk, start + fields + 92, bytes));
            if (found.size() == names.length) break;
        }
        return found;
    }

    private static byte[] range(ZipFile zip, String asset, ZipEntry first, long chunk, long offset, int size) throws IOException {
        byte[] bytes = new byte[size];
        for (int done = 0; done < size;) {
            long pos = offset + done;
            ZipEntry entry = chunk == 0 || pos < chunk ? first : zip.getEntry(asset + ".split" + pos / chunk);
            long within = chunk == 0 ? pos : pos % chunk;
            if (entry == null || within >= entry.getSize()) throw new EOFException();
            int count = (int)Math.min(size - done, entry.getSize() - within);
            try (DataInputStream in = new DataInputStream(zip.getInputStream(entry))) {
                for (long remaining = within; remaining > 0;) {
                    long skipped = in.skip(remaining);
                    if (skipped == 0) { if (in.read() == -1) throw new EOFException(); skipped = 1; }
                    remaining -= skipped;
                }
                in.readFully(bytes, done, count);
            }
            done += count;
        }
        return bytes;
    }

    private OpenDsPanelTextures() {}
}
