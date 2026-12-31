package com.openbonk.dataprep;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Restore native Unity component fields using the scenes selected by the player. */
final class SteamSceneFields {
    private static final int MAX_SCENE = 32 * 1024 * 1024;
    private static final int MAX_TOTAL = 48 * 1024 * 1024;
    private static final String PREFIX = "assets/bin/Data/";
    private final Map<String, byte[]> sources = new HashMap<>();
    private final Set<String> pending = new HashSet<>();
    private final JSONObject entries;

    SteamSceneFields(JSONObject recipe, ZipFile steam, String root) throws IOException {
        try {
            JSONObject files = recipe.getJSONObject("sources");
            entries = recipe.getJSONObject("entries");
            if (files.length() == 0 || files.length() > 3 || entries.length() == 0 || entries.length() > 128)
                throw new IOException("Invalid scene count");
            int total = 0;
            for (Iterator<String> keys = files.keys(); keys.hasNext();) {
                String name = keys.next();
                JSONObject file = files.getJSONObject(name);
                int length = file.getInt("size");
                if (!name.matches("level[124]") || length <= 0 || length > MAX_SCENE || length > MAX_TOTAL - total)
                    throw new IOException("Invalid Steam scene");
                total += length;
                ZipEntry source = findSource(steam, root, name);
                if (source.getSize() != length) throw new IOException("Steam scene size differs");
                byte[] bytes = new byte[length];
                try (DataInputStream input = new DataInputStream(steam.getInputStream(source))) {
                    input.readFully(bytes);
                    if (input.read() != -1 || !SteamEnginePrograms.hash(bytes).equals(file.getString("sha256")))
                        throw new IOException("Steam scene checksum differs");
                }
                sources.put(name, bytes);
            }
            Set<String> used = new HashSet<>();
            for (Iterator<String> keys = entries.keys(); keys.hasNext();) {
                String name = keys.next();
                String src = entries.getJSONObject(name).getString("source");
                if (!sources.containsKey(src) || !name.matches(PREFIX + src + "(?:\\.split(?:0|[1-9][0-9]*))?"))
                    throw new IOException("Scene refers to the wrong Steam file");
                pending.add(name);
                used.add(src);
            }
            if (!used.equals(sources.keySet())) throw new IOException("Unused Steam scene");
        } catch (JSONException ex) {
            throw new IOException("Invalid scene field recipe", ex);
        }
    }

    private static ZipEntry findSource(ZipFile zip, String root, String name) throws IOException {
        ZipEntry match = null;
        for (Enumeration<? extends ZipEntry> files = zip.entries(); files.hasMoreElements();) {
            ZipEntry candidate = files.nextElement();
            String path = candidate.getName();
            if (candidate.isDirectory() || !(path.equals(name) || path.equals("Megabonk_Data/" + name)
                    || path.endsWith("/Megabonk_Data/" + name))) continue;
            if (match != null || !path.equals(root + name)) throw new IOException("Conflicting Steam scene roots");
            match = candidate;
        }
        if (match == null) throw new IOException("Steam scene missing");
        return match;
    }

    boolean has(String entry) { return pending.contains(entry); }

    byte[] restore(String entry, byte[] target) throws IOException {
        if (!pending.remove(entry)) throw new IOException("Unexpected scene split");
        try {
            JSONObject part = entries.getJSONObject(entry);
            byte[] source = sources.get(part.getString("source"));
            JSONArray ranges = part.getJSONArray("ranges");
            if (ranges.length() == 0 || ranges.length() > 100000) throw new IOException("Invalid scene field count");
            int end = 0;
            for (int i = 0; i < ranges.length(); i++) {
                JSONArray row = ranges.getJSONArray(i);
                int dst = row.getInt(0), src = row.getInt(1), size = row.getInt(2);
                if (row.length() != 3 || dst < end || src < 0 || size <= 0
                        || size > target.length - dst || size > source.length - src)
                    throw new IOException("Invalid scene field range");
                end = dst + size;
                for (int index = dst; index < end; index++)
                    if (target[index] != 0) throw new IOException("Scene destination already has a value");
                System.arraycopy(source, src, target, dst, size);
            }
            if (!SteamEnginePrograms.hash(target).equals(part.getString("sha256")))
                throw new IOException("Restored scene differs");
            return target;
        } catch (JSONException ex) {
            throw new IOException("Invalid scene field range", ex);
        }
    }

    void finish() throws IOException {
        if (!pending.isEmpty()) throw new IOException("Missing scene splits");
    }
}
