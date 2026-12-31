package com.openbonk.dataprep;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.json.JSONArray;
import org.json.JSONObject;

public final class SceneFieldsCheck {
    private static final String ROOT = "steam/Megabonk_Data/";
    private static final String SPLIT = "assets/bin/Data/level1.split0";
    private static final byte[] SOURCE = {10, 20, 30, 40};
    private static final byte[] BASE = {6, 0, 0, 7};
    private static final byte[] EXPECTED = {6, 20, 30, 7};

    private static JSONObject recipe() throws Exception {
        JSONObject file = new JSONObject().put("size", SOURCE.length).put("sha256", SteamEnginePrograms.hash(SOURCE));
        JSONArray range = new JSONArray().put(1).put(1).put(2);
        JSONObject split = new JSONObject().put("source", "level1").put("sha256", SteamEnginePrograms.hash(EXPECTED))
                .put("ranges", new JSONArray().put(range));
        return new JSONObject().put("sources", new JSONObject().put("level1", file))
                .put("entries", new JSONObject().put(SPLIT, split));
    }

    private interface Check { void run() throws Exception; }

    private static void expectFailure(String message, Check check) throws Exception {
        try {
            check.run();
        } catch (IOException expected) {
            if (expected.getMessage().equals(message)) return;
            throw expected;
        }
        throw new AssertionError("Expected " + message);
    }

    public static void main(String[] args) throws Exception {
        File file = File.createTempFile("opends-scene-fields-", ".zip");
        try {
            try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(file.toPath()))) {
                out.putNextEntry(new ZipEntry(ROOT + "level1"));
                out.write(SOURCE);
                out.closeEntry();
            }
            try (ZipFile zip = new ZipFile(file)) {
                SteamSceneFields fields = new SteamSceneFields(recipe(), zip, ROOT);
                expectFailure("Missing scene splits", fields::finish);
                if (!fields.has(SPLIT) || !Arrays.equals(EXPECTED, fields.restore(SPLIT, BASE.clone())))
                    throw new AssertionError("Incorrect scene reconstruction");
                fields.finish();
                expectFailure("Unexpected scene split", () -> fields.restore(SPLIT, BASE.clone()));
                expectFailure("Conflicting Steam scene roots", () -> new SteamSceneFields(recipe(), zip, "other/Megabonk_Data/"));
                expectFailure("Scene destination already has a value",
                        () -> new SteamSceneFields(recipe(), zip, ROOT).restore(SPLIT, EXPECTED.clone()));
                JSONObject wrongSource = recipe();
                wrongSource.getJSONObject("sources").getJSONObject("level1").put("sha256", SteamEnginePrograms.hash(BASE));
                expectFailure("Steam scene checksum differs", () -> new SteamSceneFields(wrongSource, zip, ROOT));
                JSONObject wrongResult = recipe();
                wrongResult.getJSONObject("entries").getJSONObject(SPLIT).put("sha256", SteamEnginePrograms.hash(BASE));
                expectFailure("Restored scene differs", () -> new SteamSceneFields(wrongResult, zip, ROOT).restore(SPLIT, BASE.clone()));
            }
        } finally {
            Files.deleteIfExists(file.toPath());
        }
        System.out.println("PASS: install-time scene fields, Steam folder selection and data checksums");
    }
}
