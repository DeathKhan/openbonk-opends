// SPDX-License-Identifier: GPL-3.0-or-later
package com.megabonk.launcher;

import static com.megabonk.launcher.LauncherUpdatePolicy.*;
import static com.megabonk.launcher.LauncherUpdatePolicy.Status.*;

public final class UpdatePolicyCheck {
    static final String TAG_NAME="v0.2.0-beta";
    static final String URL="https://github.com/DeathKhan/openbonk-opends/releases/download/v0.2.0-beta/OpenBonk-OpenDS.apk";
    static final String SUM="0123456789abcdef".repeat(4);

    private static void expect(Status expected, Status actual) {
        if (expected != actual) throw new AssertionError("Expected "+expected+", got "+actual);
    }
    public static void main(String[] args) {
        if (args.length==8) {
            expect(Status.valueOf(args[7]),check(APP,1,Integer.parseInt(args[0]),args[1],Long.parseLong(args[2]),
                    args[3],args[4],Long.parseLong(args[5]),args[6]));
            System.out.println("Feed decision passed: "+args[7]);
            return;
        }
        expect(AVAILABLE,check(APP,4,1,APP,5,TAG_NAME,URL,10,SUM));
        expect(CURRENT,check(APP,5,1,APP,5,TAG_NAME,URL,10,SUM));
        expect(CURRENT,check(APP,6,1,APP,5,TAG_NAME,URL,10,SUM));
        expect(NO_RELEASE,check(APP,4,1,APP,0,"","",-1,""));
        expect(INVALID,check(APP,4,1,APP,0,"","wrong",-1,""));
        expect(PREVIEW,check(APP+".preview",4,1,APP,5,TAG_NAME,URL,10,SUM));
        expect(INVALID,check(APP,4,1,"other",5,TAG_NAME,URL,10,SUM));
        expect(INVALID,check(APP,4,1,"",48,"v0.1.46-beta","https://github.com/martin2844/OpenBonk/releases/download/v0.1.46-beta/OpenBonk.apk",64984804,SUM));
        expect(INVALID,check(APP,4,2,APP,5,TAG_NAME,URL,10,SUM));
        for(String address:new String[]{URL+".zip",URL.replace("DeathKhan","other"),URL.replace("0.2","0.3"),URL.replace("https:","http:"),URL+"?file=other"})
            expect(INVALID,check(APP,4,1,APP,5,TAG_NAME,address,10,SUM));
        expect(INVALID,check(APP,4,1,APP,5,TAG_NAME,URL,MAX_SIZE+1,SUM));
        expect(INVALID,check(APP,4,1,APP,5,TAG_NAME,URL,10,""));
        expect(INVALID,check(APP,4,1,APP,-1,TAG_NAME,URL,10,SUM));
        System.out.println("PASS: OpenDS update channel, package, version, asset and size checks");
    }
}
