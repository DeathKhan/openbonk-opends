package com.megabonk.launcher;
import org.json.*;
public final class ConfigCheck {
    static int checks;
    static void valid(JSONObject value) throws Exception { LauncherControllerRules.validate(value); checks++; }
    static void invalid(JSONObject value) throws Exception { try { LauncherControllerRules.validate(value);throw new AssertionError("Accepted invalid settings: "+value); } catch(JSONException expected){ checks++; } }
    public static void main(String[] args) throws Exception {
        valid(LauncherControllerRules.defaults());
        JSONObject rule=LauncherControllerRules.rule(5), settings=LauncherControllerRules.defaults().put("enabled",true).put("rules",new JSONArray().put(rule));
        valid(settings); valid(new JSONObject(settings.toString()));
        invalid(new JSONObject(settings.toString()).put("version",2));
        invalid(new JSONObject(settings.toString()).put("enabled","true"));
        invalid(new JSONObject(settings.toString()).put("rules",new JSONArray().put(rule).put(rule)));
        for(String key:new String[]{"button","tapAction","holdAction","holdDelayMs","pressMs","repeatGapMs"}) {
            JSONObject copy=new JSONObject(settings.toString());copy.getJSONArray("rules").getJSONObject(0).put(key,-1);invalid(copy);
            copy=new JSONObject(settings.toString());copy.getJSONArray("rules").getJSONObject(0).put(key,1.5);invalid(copy);
        }
        JSONObject copy=new JSONObject(settings.toString());copy.getJSONArray("rules").getJSONObject(0).put("repeatGapMs",19);invalid(copy);
        copy=new JSONObject(settings.toString());copy.getJSONArray("rules").getJSONObject(0).remove("repeat");invalid(copy);
        copy=new JSONObject(settings.toString());copy.getJSONArray("rules").getJSONObject(0).put("button",9);valid(copy);
        copy.getJSONArray("rules").getJSONObject(0).put("button",10);invalid(copy);
        JSONArray all=new JSONArray();for(int i=0;i<LauncherControllerRules.BUTTONS.length;i++)all.put(LauncherControllerRules.rule(i));valid(new JSONObject(settings.toString()).put("rules",all));
        copy=new JSONObject(settings.toString());LauncherControllerRules.putRightStick(copy,12,13,false,true);valid(copy);
        LauncherControllerRules.putRightStick(copy,-1,-1,false,false);valid(copy);
        for(int[] axes:new int[][]{{12,12},{12,-1},{-1,12},{12,64},{-2,-2}}){copy=new JSONObject(settings.toString());LauncherControllerRules.putRightStick(copy,axes[0],axes[1],false,false);invalid(copy);}
        copy=new JSONObject(settings.toString());copy.put("lookAxisX",12);invalid(copy);
        valid(new JSONObject(settings.toString()).put("digitalMove",true));invalid(new JSONObject(settings.toString()).put("digitalMove",1));invalid(new JSONObject(settings.toString()).put("lookInvertY","no"));
        System.out.println("PASS launcher controller configuration: "+checks+" assertions");
    }
}
