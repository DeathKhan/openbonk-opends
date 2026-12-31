package com.megabonk.launcher;

import java.io.*;
import java.nio.file.*;
import java.util.zip.*;

public final class FolderCheck {
    static final class Directory implements LauncherGameFolder.Source {
        final Path root;
        Directory(Path root) { this.root = root; }
        public boolean directory(String path) { return Files.isDirectory(root.resolve(path)); }
        public long length(String path) throws IOException { return Files.size(root.resolve(path)); }
        public InputStream open(String path) throws IOException { return Files.newInputStream(root.resolve(path)); }
    }
    static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    public static void main(String[] args) throws Exception {
        String good = "\"AppState\" { \"appid\" \"3405340\" \"installdir\" \"My Megabonk\" \"StateFlags\" \"4\" }";
        check("My Megabonk".equals(LauncherGameFolder.installDirectory(
            new ByteArrayInputStream(good.getBytes("UTF-8")))), "alternate library name");
        for (String bad : new String[]{good.replace("3405340","2"), good.replace("My Megabonk","../other"),
                                       good.replace("\"4\"", "\"1026\""),good+good,""}) {
            try {
                LauncherGameFolder.installDirectory(new ByteArrayInputStream(bad.getBytes("UTF-8")));
                throw new AssertionError("accepted invalid library manifest");
            } catch (IOException expected) { }
        }
        Path path = Files.createTempDirectory("opends-folder");
        Path game = Files.createDirectory(path.resolve("input"));
        Path work = Files.createDirectory(path.resolve("private"));
        Directory input = new Directory(game);
        LauncherGameFolder sample = new LauncherGameFolder("sample", new String[]{"sample"}, new long[]{3},
            new String[]{"ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"});
        for (String invalid : new String[]{"ab", "abcx", "abd"}) {
            Files.write(game.resolve("sample"), invalid.getBytes("UTF-8"));
            try { sample.stage(input, work.toFile(), x -> {}); throw new AssertionError("accepted bad input"); }
            catch (IOException expected) { check(work.toFile().list().length == 0, "partial ZIP retained"); }
        }
        Files.write(game.resolve("sample"), "abc".getBytes("UTF-8"));
        Thread.currentThread().interrupt();
        try { sample.stage(input, work.toFile(), x -> {}); throw new AssertionError("cancel ignored"); }
        catch (InterruptedIOException expected) { Thread.interrupted(); }
        check(work.toFile().list().length == 0, "cancelled ZIP retained");
        File valid = sample.stage(input, work.toFile(), x -> {});
        try (ZipFile zip = new ZipFile(valid)) {
            check(zip.size() == 1 && zip.getEntry("Megabonk_Data/sample") != null, "bad layout");
        }
        Files.delete(valid.toPath());
        Files.delete(game.resolve("sample")); Files.delete(game);
        for (String root : args) {
            Directory source = new Directory(Paths.get(root));
            LauncherGameFolder build = LauncherGameFolder.identify(source);
            int[] last = {-1};
            File archive = build.stage(source, work.toFile(), x -> {
                check(x > last[0] && x <= 100, "nonmonotonic progress");
                last[0] = x;
            });
            try {
                check(last[0] == 100, "incomplete progress");
                check(OriginalGameDataValidator.valid(archive), "manual ZIP validator rejected " + build.platform);
                SteamZipInstallerCheck.main(new String[]{archive.getAbsolutePath()});
                System.out.println(build.platform + " folder passed the manual ZIP validator");
            } finally { Files.delete(archive.toPath()); }
        }
        Files.delete(work); Files.delete(path);
        System.out.println("PASS: folder import, cancellation and rejection");
    }
}
