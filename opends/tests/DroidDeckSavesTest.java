// SPDX-License-Identifier: GPL-3.0-or-later
package com.megabonk.launcher;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class DroidDeckSavesTest {
    private static final byte[] KEY = {(byte)0xd9,0x40,(byte)0x84,0x0d,0x5a,(byte)0xe7,(byte)0xc7,(byte)0x90,0x7b,0x09,0x24,0x37,(byte)0xbc,0x0c,0x5b,0x44,(byte)0xaa,(byte)0xf7,0x0e,0x27,0x3e,0x12,(byte)0xd0,(byte)0xfb,0x4d,(byte)0xa2,(byte)0xb8,(byte)0xc7,0x67,(byte)0xcc,(byte)0x91,0x1d};
    private static final byte[] IV = {0x37,(byte)0x86,0x4e,(byte)0xf1,0x5c,0x24,(byte)0xbc,0x0a,(byte)0xcb,(byte)0xc6,0x0e,0x39,0x78,(byte)0xef,0x1f,0x06};

    private static byte[] encrypt(String json) throws Exception {
        Cipher c = Cipher.getInstance("AES/CBC/PKCS5Padding");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(KEY, "AES"), new IvParameterSpec(IV));
        byte[] enc = c.doFinal(json.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encode(enc);
    }

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    private static final class MemStore implements LauncherDroidDeckSaves.Store {
        final Map<String, Map<String, byte[]>> data = new LinkedHashMap<>();
        void put(String acc, byte[] prog, byte[] stats) {
            Map<String, byte[]> m = data.computeIfAbsent(acc, k -> new LinkedHashMap<>());
            m.put("progression.json", prog);
            m.put("stats.json", stats);
        }
        @Override public List<String> listAccounts() {
            List<String> out = new ArrayList<>();
            for (Map.Entry<String, Map<String, byte[]>> e : data.entrySet()) {
                if (e.getValue().containsKey("progression.json") && e.getValue().containsKey("stats.json"))
                    out.add(e.getKey());
            }
            Collections.sort(out);
            return out;
        }
        @Override public byte[] readFile(String acc, String name) {
            Map<String, byte[]> m = data.get(acc);
            return m == null ? null : m.get(name);
        }
        @Override public void writeFile(String acc, String name, byte[] bytes) {
            data.computeIfAbsent(acc, k -> new LinkedHashMap<>()).put(name, bytes.clone());
        }
    }

    public static void main(String[] args) throws Exception {
        File tmp = Files.createTempDirectory("opends-dd-saves").toFile();
        try {
            byte[] progA = encrypt("{\"silver\":100,\"achievements\":[\"a1\"],\"shopItems\":{},\"characterProgression\":{\"1\":5}}");
            byte[] statsA = encrypt("{\"stats\":{\"kills\":42},\"times\":{},\"enemyLogs\":{}}");
            byte[] progB = encrypt("{\"silver\":250,\"achievements\":[\"a1\",\"a2\"],\"shopItems\":{},\"characterProgression\":{\"1\":9}}");
            byte[] statsB = encrypt("{\"stats\":{\"kills\":120},\"times\":{},\"enemyLogs\":{}}");
            byte[] progC = encrypt("{\"silver\":333,\"achievements\":[\"a1\"],\"shopItems\":{},\"characterProgression\":{\"1\":7}}");
            byte[] progMod = encrypt("{\"silver\":999,\"achievements\":[\"a1\"],\"shopItems\":{},\"characterProgression\":{\"1073741824\":1}}");

            MemStore remote = new MemStore();
            // 1. Both empty -> MISSING_BOTH
            check(LauncherDroidDeckSaves.inspect(tmp, remote, null, null).state == LauncherDroidDeckSaves.State.MISSING_BOTH,
                "Expected MISSING_BOTH");

            // 2. Remote has Steam64 account, local empty -> IMPORT_SAFE
            remote.put("76561198058767627", progA, statsA);
            LauncherDroidDeckSaves.Status st = LauncherDroidDeckSaves.inspect(tmp, remote, null, null);
            check(st.state == LauncherDroidDeckSaves.State.IMPORT_SAFE, "Expected IMPORT_SAFE");
            check("76561198058767627".equals(st.remote.account), "Expected Steam64 account");

            // 3. Import -> IN_SYNC
            String d1 = LauncherDroidDeckSaves.importFromDroidDeck(tmp, remote);
            check(LauncherDroidDeckSaves.inspect(tmp, remote, d1, d1).state == LauncherDroidDeckSaves.State.IN_SYNC,
                "Expected IN_SYNC after import");

            // 4. Local changes -> EXPORT_SAFE -> export updates Steam64 & backs up remote
            File localDir = new File(tmp, "Saves/CloudDir/0");
            Files.write(new File(localDir, "progression.json").toPath(), progB);
            Files.write(new File(localDir, "stats.json").toPath(), statsB);
            check(LauncherDroidDeckSaves.inspect(tmp, remote, d1, d1).state == LauncherDroidDeckSaves.State.EXPORT_SAFE,
                "Expected EXPORT_SAFE after local edit");
            String d2 = LauncherDroidDeckSaves.exportToDroidDeck(tmp, remote);
            check(Arrays.equals(remote.readFile("76561198058767627", "progression.json"), progB),
                "Remote should receive progB");
            check(LauncherDroidDeckSaves.inspect(tmp, remote, d2, d2).state == LauncherDroidDeckSaves.State.IN_SYNC,
                "Expected IN_SYNC after export");

            // 5. Both sides diverge -> CONFLICT
            Files.write(new File(localDir, "progression.json").toPath(), progC);
            remote.put("76561198058767627", progA, statsA);
            check(LauncherDroidDeckSaves.inspect(tmp, remote, d2, d2).state == LauncherDroidDeckSaves.State.CONFLICT,
                "Expected CONFLICT when both sides changed");

            // 6. Modded local save refused on export (remote stays untouched)
            Files.write(new File(localDir, "progression.json").toPath(), progMod);
            boolean threwMod = false;
            try { LauncherDroidDeckSaves.exportToDroidDeck(tmp, remote); }
            catch (LauncherSaveCheck.ModDataException expected) { threwMod = true; }
            check(threwMod, "Expected ModDataException when exporting modded save");
            check(Arrays.equals(remote.readFile("76561198058767627", "progression.json"), progA),
                "Remote must remain untouched when export fails");

            // 7. Backup retention (max 5) & restore
            LauncherDroidDeckSaves.Snapshot snapA = new LauncherDroidDeckSaves.Snapshot("0", progA, statsA, d1);
            File lastBackup = null;
            for (int i = 0; i < 7; i++) {
                lastBackup = LauncherDroidDeckSaves.backupSnapshot(tmp, "droiddeck-local", snapA);
                Thread.sleep(2);
            }
            File[] kept = new File(tmp, "Saves/Backups").listFiles((d, n) -> n.startsWith("droiddeck-local-"));
            check(kept != null && kept.length == LauncherDroidDeckSaves.MAX_BACKUPS,
                "Expected pruning to MAX_BACKUPS=5, got " + (kept == null ? 0 : kept.length));

            LauncherDroidDeckSaves.restoreBackup(lastBackup, tmp, "0");
            check(Arrays.equals(Files.readAllBytes(new File(localDir, "progression.json").toPath()), progA),
                "Restore should recover progA");

            System.out.println("PASS: DroidDeck save bridge (import, export, conflict, vanilla guard, 5-backup pruning, restore)");
        } finally {
            deleteAll(tmp);
        }
    }

    private static void deleteAll(File f) {
        if (f.isDirectory()) {
            File[] list = f.listFiles();
            if (list != null) for (File c : list) deleteAll(c);
        }
        f.delete();
    }
}
