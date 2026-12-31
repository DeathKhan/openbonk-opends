package com.megabonk.launcher;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;
import java.io.File;
import java.util.zip.ZipFile;

/** Exercised as a separate uid with no storage permissions. Does not install or launch the game. */
public final class SourceProbe extends Activity {
    private TextView output;
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        output = new TextView(this);
        output.setTextSize(21);
        output.setGravity(17);
        setContentView(output);
        if (state != null) return;
        Uri tree = LauncherDroidDeck.saved(this);
        if (tree == null) startActivityForResult(LauncherDroidDeck.picker(this), 1);
        else check(tree);
    }
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result == RESULT_OK && data != null && data.getData() != null) check(data.getData());
        else finish();
    }
    private void check(Uri tree) {
        output.setText("Checking game files…");
        new Thread(() -> {
            try {
                LauncherDroidDeck source = new LauncherDroidDeck(this, tree);
                LauncherGameFolder folder = LauncherGameFolder.identify(source);
                File archive = folder.stage(source, getFilesDir(), pct ->
                    runOnUiThread(() -> output.setText("Checking game files… " + pct + "%")));
                try (ZipFile zip = new ZipFile(archive)) {
                    boolean persisted = LauncherDroidDeck.remember(this, tree, folder);
                    String result = folder.platform + " · " + zip.size() + " verified files · " +
                        folder.bytes + " bytes · saved permission " + persisted;
                    Log.i("OpenDSFiles", result);
                    runOnUiThread(() -> output.setText(result));
                } finally { archive.delete(); }
            } catch (Exception e) {
                Log.e("OpenDSFiles", "Read failed", e);
                runOnUiThread(() -> output.setText(e.getClass().getSimpleName()));
            }
        }).start();
    }
}
