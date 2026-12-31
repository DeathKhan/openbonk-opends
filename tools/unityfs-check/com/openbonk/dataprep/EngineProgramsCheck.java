package com.openbonk.dataprep;

import java.io.*;
import java.util.Arrays;
import org.json.*;

public final class EngineProgramsCheck {
    private static final String ENTRY = "assets/bin/Data/sharedassets1.assets.split7";
    private static final byte[] PROGRAM = {11, 12, 13, 14};
    private static final byte[] EXPECTED = {97, 11, 0, 13, 14, 98};

    private static SteamEnginePrograms recipe(String mask, byte[] donor) throws Exception {
        JSONObject span = new JSONObject().put("offset", 1).put("source_offset", 0).put("size", 4)
            .put("program", SteamEnginePrograms.hash(PROGRAM)).put("program_size", PROGRAM.length).put("mask", mask);
        JSONObject part = new JSONObject().put("sha256", SteamEnginePrograms.hash(EXPECTED))
            .put("spans", new JSONArray().put(span));
        return new SteamEnginePrograms(new JSONObject().put(ENTRY, part), key -> new ByteArrayInputStream(donor));
    }

    private interface Action { void run() throws Exception; }
    private static void reject(Action action) throws Exception {
        try { action.run(); } catch (IOException expected) { return; }
        throw new AssertionError("invalid engine program patch accepted");
    }

    public static void main(String[] args) throws Exception {
        byte[] empty = {97, 0, 0, 0, 0, 98};
        SteamEnginePrograms programs = recipe("DQ==", PROGRAM);
        if (!programs.has(ENTRY) || !Arrays.equals(EXPECTED, programs.restore(ENTRY, empty.clone())))
            throw new AssertionError("incorrect shader restore");
        programs.finish();
        reject(() -> programs.restore(ENTRY, empty.clone()));
        reject(() -> recipe("DQ==", PROGRAM).finish());
        reject(() -> recipe("DQ==", new byte[]{11,12,13,15}).restore(ENTRY, empty.clone()));
        reject(() -> recipe("DQ==", PROGRAM).restore(ENTRY, EXPECTED.clone()));
        reject(() -> recipe("", PROGRAM).restore(ENTRY, empty.clone()));
        reject(() -> recipe("Dw==", PROGRAM).restore(ENTRY, empty.clone()));
        System.out.println("PASS: shader source checksum, sparse restore, missing split and invalid input handling");
    }
}
