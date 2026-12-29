package com.megabonk.launcher;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

/** Dedicated settings file shared with Unity; normal in-game bindings are untouched. */
final class LauncherControllerRules {
    static final String[] BUTTONS = {"A", "B", "X", "Y", "LB", "RB", "LT", "RT", "L3", "R3"};
    private static File path(Context context) throws IOException {
        File dir = context.getExternalFilesDir(null);
        if (dir == null) throw new IOException("App storage is unavailable");
        return new File(dir, "controller-activators.json");
    }
    static JSONObject defaults() throws JSONException {
        return new JSONObject().put("version", 1).put("enabled", false).put("rules", new JSONArray());
    }
    static JSONObject rule(int button) throws JSONException {
        return new JSONObject().put("button", button).put("enabled", false).put("tapAction", 1).put("holdAction", 2)
            .put("tapOnPress", true).put("keepTapOnHold", false).put("holdDelayMs", 300)
            .put("repeat", true).put("pressMs", 20).put("repeatGapMs", 20);
    }
    static JSONObject load(Context context) throws Exception {
        File file = path(context);
        if (!file.exists() && !new File(file + ".bak").exists()) return defaults();
        byte[] bytes = new AtomicFile(file).readFully();
        if (bytes.length > 32768) throw new IOException("Controller settings are too large");
        JSONObject result = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        validate(result); return result;
    }
    static void validate(JSONObject value) throws JSONException {
        number(value, "version", 1, 1); flag(value, "enabled");
        JSONArray rules = value.getJSONArray("rules");
        if (rules.length() > BUTTONS.length) throw new JSONException("Too many controller rules");
        int seen = 0;
        for (int i = 0; i < rules.length(); i++) {
            JSONObject r = rules.getJSONObject(i); int button = number(r, "button", 0, BUTTONS.length - 1);
            if ((seen & (1 << button)) != 0) throw new JSONException("Duplicate controller button");
            seen |= 1 << button;
            flag(r, "enabled"); flag(r, "tapOnPress"); flag(r, "keepTapOnHold"); flag(r, "repeat");
            number(r, "tapAction", 0, 8); number(r, "holdAction", 0, 8);
            number(r, "holdDelayMs", 100, 3000); number(r, "pressMs", 1, 2000); number(r, "repeatGapMs", 20, 2000);
        }
        // Stick settings are optional: files saved before 0.1.46 do not have them.
        if (value.has("lookAxisX") || value.has("lookAxisY")) {
            int x = number(value, "lookAxisX", -1, 63), y = number(value, "lookAxisY", -1, 63);
            if ((x < 0) != (y < 0) || (x >= 0 && x == y)) throw new JSONException("Invalid right stick");
        }
        for (String key : new String[]{"lookInvertX", "lookInvertY", "digitalMove"}) if (value.has(key)) flag(value, key);
    }
    /** Axes of -1 return the right stick to automatic. */
    static void putRightStick(JSONObject value, int x, int y, boolean invertX, boolean invertY) throws JSONException {
        value.put("lookAxisX", x).put("lookAxisY", y).put("lookInvertX", invertX).put("lookInvertY", invertY);
    }
    private static void flag(JSONObject o, String key) throws JSONException {
        if (!(o.get(key) instanceof Boolean)) throw new JSONException("Invalid " + key);
    }
    private static int number(JSONObject o, String key, int min, int max) throws JSONException {
        Object n = o.get(key);
        if (!(n instanceof Number) || ((Number)n).doubleValue() != ((Number)n).intValue()) throw new JSONException("Invalid " + key);
        int value = ((Number)n).intValue();
        if (value < min || value > max) throw new JSONException("Out of range: " + key);
        return value;
    }
    static void save(Context context, JSONObject value) throws Exception {
        validate(value);
        AtomicFile file = new AtomicFile(path(context)); FileOutputStream out = null;
        try { out = file.startWrite(); out.write(value.toString().getBytes(StandardCharsets.UTF_8)); file.finishWrite(out); }
        catch (Exception e) { if (out != null) file.failWrite(out); throw e; }
    }
}
