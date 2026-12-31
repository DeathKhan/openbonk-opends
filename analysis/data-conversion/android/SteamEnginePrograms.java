package com.openbonk.dataprep;

import java.io.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import org.json.*;

/** Installs independently compiled Android shader programs into the matching Unity splits. */
public final class SteamEnginePrograms {
    public interface Files { InputStream open(String name) throws IOException; }
    private static final int MAX_PROGRAM = 8 * 1024 * 1024, MAX_TOTAL = 32 * 1024 * 1024;
    private final JSONObject entries;
    private final Files assets;
    private final Set<String> pending = new HashSet<>();
    private final Map<String,byte[]> cache = new HashMap<>();
    private int bytesCached;

    public SteamEnginePrograms(JSONObject entries, Files assets) throws IOException {
        if (entries == null || assets == null || entries.length() == 0 || entries.length() > 1024)
            throw new IOException("invalid engine program index");
        this.entries = entries;
        this.assets = assets;
        Iterator<String> keys = entries.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!key.matches("assets/bin/Data/(?:sharedassets[0-9]+\\.assets(?:\\.split[0-9]+)?|[0-9a-f]{32})"))
                throw new IOException("invalid engine program destination");
            pending.add(key);
        }
    }

    public static String hash(byte[] data) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder result = new StringBuilder(64);
            for (byte b : digest) result.append(String.format(Locale.ROOT, "%02x", b & 255));
            return result.toString();
        } catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }

    private byte[] program(String id, int length) throws IOException {
        if (!id.matches("[0-9a-f]{64}") || length <= 0 || length > MAX_PROGRAM)
            throw new IOException("invalid engine program");
        byte[] stored = cache.get(id);
        if (stored != null) {
            if (stored.length != length) throw new IOException("conflicting engine program sizes");
            return stored;
        }
        if (length > MAX_TOTAL - bytesCached) throw new IOException("engine programs exceed size limit");
        stored = new byte[length];
        try (DataInputStream input = new DataInputStream(assets.open(id))) {
            input.readFully(stored);
            if (input.read() != -1 || !hash(stored).equals(id)) throw new IOException("engine program differs");
        }
        cache.put(id, stored);
        bytesCached += length;
        return stored;
    }

    boolean has(String entry) { return pending.contains(entry); }

    byte[] restore(String entry, byte[] target) throws IOException {
        if (!pending.remove(entry)) throw new IOException("unexpected engine program entry");
        try {
            JSONObject data = entries.getJSONObject(entry);
            JSONArray spans = data.getJSONArray("spans");
            if (spans.length() == 0 || spans.length() > 1024) throw new IOException("invalid engine program spans");
            int end = 0;
            for (int i = 0; i < spans.length(); i++) {
                JSONObject span = spans.getJSONObject(i);
                int offset = span.getInt("offset"), sourceOffset = span.getInt("source_offset"), size = span.getInt("size");
                byte[] source = program(span.getString("program"), span.getInt("program_size"));
                if (size <= 0 || offset < end || size > target.length - offset ||
                    sourceOffset < 0 || size > source.length - sourceOffset) throw new IOException("invalid engine program range");
                byte[] mask = Base64.getDecoder().decode(span.getString("mask"));
                if (mask.length != (size + 7) / 8) throw new IOException("invalid engine program mask");
                for (int j = 0; j < size; j++) {
                    if (target[offset + j] != 0) throw new IOException("engine program destination is occupied");
                    if ((mask[j / 8] & (1 << (j % 8))) != 0) target[offset + j] = source[sourceOffset + j];
                }
                end = offset + size;
            }
            if (!hash(target).equals(data.getString("sha256"))) throw new IOException("restored engine program split differs");
        } catch (JSONException | IllegalArgumentException e) {
            throw new IOException("invalid engine program recipe", e);
        }
        return target;
    }

    void finish() throws IOException {
        if (!pending.isEmpty()) throw new IOException("missing engine program splits");
    }
}
