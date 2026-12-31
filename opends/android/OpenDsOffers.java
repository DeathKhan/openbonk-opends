// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

/** Values are the published OpenDsChoices kinds, never inferred from translated text. */
final class OpenDsOffers {
    static final int TAKE=1, LOCKED=7, BANISH=19, CANCEL=20, TARGET=21, OWNED=22,
        DISABLED_TOOL=23, BUY=24, UNAFFORDABLE=25, CHEST=26, SHOP_BUY=28, SHOP_REFUND=29, UNLOCK_BUY=38, CHEST_OPEN=40, CHEST_TAKE=41, CHEST_LEAVE=42,
        ENCOUNTER=6, MICROWAVE=44, MICROWAVE_LOCKED=45, LEAVE=46, DECLINE=47, ENCOUNTER_LOCKED=48;
    static final int SETUP_DETAILS=79, SETUP_DETAILS_WITH_ART=80;
    static final int MENU_BACK=39, OPEN_UNLOCKS=73, DASHBOARD_CLAIM=74;
    static boolean shrine(String info) {
        return info!=null && info.indexOf('\n')>0 && (info.startsWith("shrine2\t") || info.startsWith("shrine\t"));
    }
    static int titleEntry(String scene) {
        if ("Shop".equals(scene)) return OpenDsShop.OPEN;
        if ("Unlocks".equals(scene)) return OPEN_UNLOCKS;
        return -1;
    }
    static final int PAUSE_RESUME=81, PAUSE_MAP=82, PAUSE_SETTINGS=83, PAUSE_RESTART=84,
        PAUSE_EXIT=85, PAUSE_MAP_BACK=86, PAUSE_ACCEPT=87, PAUSE_CANCEL=88;
    static int exit(int[] kinds) {
        int leave=index(kinds,LEAVE);
        return leave>=0 ? leave : index(kinds,DECLINE);
    }
    static boolean decision(int[] kinds) {
        int exit=exit(kinds);
        if(exit<0 || kinds.length<2)return false;
        boolean machine=kinds[exit]==LEAVE;
        for(int i=0;i<kinds.length;i++) {
            if(i==exit)continue;
            int k=kinds[i];
            if(machine ? k!=MICROWAVE && k!=MICROWAVE_LOCKED : k!=ENCOUNTER && k!=ENCOUNTER_LOCKED)return false;
        }
        return true;
    }
    static boolean card(int kind) {
        return kind==TAKE || kind==TARGET || kind==OWNED || kind==BUY || kind==UNAFFORDABLE;
    }
    static boolean enabled(int kind) {
        return kind!=SETUP_DETAILS && kind!=SETUP_DETAILS_WITH_ART && kind!=77 && kind!=71 && kind!=MICROWAVE_LOCKED && kind!=ENCOUNTER_LOCKED && kind!=LOCKED && kind!=30 && kind!=31 && kind!=OWNED && kind!=DISABLED_TOOL && kind!=UNAFFORDABLE;
    }
    static String action(int kind) {
        if(!enabled(kind))return "Unavailable";
        if(kind==TARGET || kind==CHEST)return "Banish";
        return kind==BUY?"Buy":"Take";
    }
    // A normal upgrade has a single full-card target in either layout.
    static String status(int kind) {
        if(kind==TAKE)return "";
        if(kind==OWNED)return "Owned";
        if(kind==UNAFFORDABLE)return "Too costly";
        return action(kind);
    }
    static int index(int[] kinds,int kind) {
        for(int i=0;i<kinds.length;i++)if(kinds[i]==kind)return i;
        return -1;
    }
    static boolean armed(int[] kinds) {
        return index(kinds,CANCEL)>=0 || index(kinds,TARGET)>=0 || index(kinds,OWNED)>=0;
    }
    static int count(int[] kinds) {
        int count=0;
        for(int k:kinds)if(card(k))count++;
        return count;
    }
    static int ready(int[] kinds,int[] commands,boolean stock,boolean visible) {
        if(!visible || stock || commands.length!=kinds.length)return 0;
        if(decision(kinds))return commands[0];
        // A chest goes through Open, a period with no buttons, then a
        // reward. Never acknowledge mixed actions during that transition.
        if(index(kinds,CHEST_OPEN)>=0)return kinds.length==1 ? commands[0] : 0;
        if(index(kinds,CHEST_TAKE)>=0) {
            int take=0;
            for(int k:kinds) {
                if(k==CHEST_TAKE)take++;
                else if(k!=CHEST && k!=CHEST_LEAVE && k!=DISABLED_TOOL)return 0;
            }
            return take==1 ? commands[0] : 0;
        }
        int n=count(kinds);
        return n>0 && n<=4 && (!armed(kinds) || index(kinds,CANCEL)>=0) ? commands[0] : 0;
    }

    /** Shop actions spend or return silver immediately. Only a second matching tap may submit. */
    static final class Confirmation {
        private int token;
        boolean active() { return token!=0; }
        boolean pending(int id) { return id!=0 && id==token; }
        boolean cancel() { boolean active=token!=0;token=0;return active; }
        boolean submit(int kind,int id) {
            boolean confirmed=pending(id);
            cancel();
            if(!enabled(kind))return false;
            if((kind==MICROWAVE || kind==SHOP_BUY || kind==SHOP_REFUND || kind==UNLOCK_BUY) && !confirmed) { token=id;return false; }
            return true;
        }
    }
    private OpenDsOffers() {}
}
