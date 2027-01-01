// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.content.SharedPreferences;

/** Preferences belong to the player. Transient camera overrides never write them. */
final class OpenDsMapOptions {
    private OpenDsMapOptions(){}
    static void load(OpenDsRoute r,SharedPreferences p) {
        int defaultProfile = OpenDsDisplayFinder.isAnbernicRgDs() ? 2 : 0; // Eco 60 on RK3568 RG DS, Quality on Duo/Thor
        r.profile=Math.min(3,Math.max(0,p.getInt("mapProfile",defaultProfile)));
        if (!p.getBoolean("mapNorthUpV2", false)) {
            r.northUp = true;
            p.edit().putBoolean("mapNorthUp", true).putBoolean("mapNorthUpV2", true).apply();
        } else {
            r.northUp = p.getBoolean("mapNorthUp", true);
        }
        r.autoBossZoom=p.getBoolean("mapBossZoom",true);
        r.onPreference=()->p.edit().putInt("mapProfile",r.profile)
                .putBoolean("mapNorthUp",r.northUp).putBoolean("mapNorthUpV2",true)
                .putBoolean("mapBossZoom",r.autoBossZoom)
                .putFloat("mapZoom",r.preferredZoom).apply();
        r.restoreZoom(p.getFloat("mapZoom",1));
    }
    static int profile(OpenDsRoute r){return r.profile;}
    static boolean northUp(OpenDsRoute r){return r.northUp;}
    static boolean autoBossZoom(OpenDsRoute r){return r.autoBossZoom;}
    static void setProfile(OpenDsRoute r,int value){
        if(value>=0 && value<=3){r.profile=value;r.savePreferences();}
    }
    static void setNorthUp(OpenDsRoute r,boolean value){
        r.northUp=value;r.recenter();r.savePreferences();
    }
    static void setAutoBossZoom(OpenDsRoute r,boolean value){
        r.autoBossZoom=value;r.applyZoom();r.savePreferences();
    }
}
