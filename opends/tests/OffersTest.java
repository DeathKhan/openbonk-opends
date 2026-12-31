// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;
import static dev.opends.OpenDsOffers.*;

public final class OffersTest {
    private static void check(boolean ok) { if(!ok)throw new AssertionError(); }
    public static void main(String[] args) {
        check(shrine("shrine2\tRare\n+\tshrine/gold\tGain 15 Gold\n-\tshrine/Difficulty\tGain 10% Difficulty"));
        check(shrine("shrine\tRare\n+\tGain 15 Gold") && !shrine("shrine2\tRare"));
        OpenDsBuilds.Plan plan=null;
        OpenDsOfferInfo info=new OpenDsOfferInfo("weapon/Frost\t2\tDamage\tSword\tDamage\tBow\tSize\tHammer","LVL 2",plan);
        check(info.detail.equals("Equipped Lv 2") && info.shared.equals("Shares Damage with Sword +1"));
        check(new OpenDsOfferInfo("item/Shield\t3","5 gold",plan).detail.equals("5 gold · Owned ×3"));
        check(new OpenDsOfferInfo("tome/Shield\t","",plan).detail.isEmpty());
        check(new OpenDsOfferInfo(null,"LVL 3",plan).detail.equals("LVL 3"));
        check(OpenDsOfferInfo.deltas("Damage: 10% → 15%\nSpeed: 0.5 → 0.6").equals(
                "Damage: 10% → 15% (+5 pts)\nSpeed: 0.5 → 0.6 (+0.1)"));
        check(OpenDsOfferInfo.deltas("Delay: 1,2s → 0,9s").equals("Delay: 1,2s → 0,9s (-0,3s)"));
        check(OpenDsOfferInfo.deltas("Luck: 2% → 1%").equals("Luck: 2% → 1% (-1 pt)"));
        check(OpenDsOfferInfo.deltas("Damage: 1x → 1.08x").equals("Damage: 1x → 1.08x (+0.08x)"));
        String unchanged="Damage: 2 → 3%\nTime: 3s → 3s\n1 → 2 more enemies\nSize: 3 → 4 on hit";
        check(OpenDsOfferInfo.deltas(unchanged).equals(unchanged));
        OpenDsBuilds.Plan active=OpenDsBuilds.presets().get(0);
        OpenDsOfferInfo comparison=new OpenDsOfferInfo("weapon/FireStaff\t1","LVL 1",active);
        check(!comparison.shared.isEmpty() && comparison.detail.equals("Equipped Lv 1"));
        OpenDsOfferInfo hidden=new OpenDsOfferInfo(null,"LVL 1",active);
        check(hidden.shared.isEmpty() && hidden.detail.equals("LVL 1"));
        check(status(TAKE).isEmpty() && status(TARGET).equals("Banish") && status(BUY).equals("Buy"));
        check(status(UNAFFORDABLE).equals("Too costly") && status(OWNED).equals("Owned"));
        int[] base={TAKE,TAKE,BANISH,5}, armed={CANCEL,TARGET,OWNED,5};
        int[] actions={80,81,82,83};
        check(count(base)==2 && count(armed)==2);
        check(!armed(base) && armed(armed) && !armed(new int[]{6,CHEST}));
        check(index(armed,CANCEL)==0 && index(base,CANCEL)==-1);
        check(ready(base,actions,false,true)==80 && ready(armed,actions,false,true)==80);
        check(ready(armed,actions,true,true)==0 && ready(armed,actions,false,false)==0);
        check(ready(new int[]{TARGET,TARGET},new int[]{1,2},false,true)==0);
        check(ready(new int[]{6,CHEST},new int[]{1,2},false,true)==0);
        check(ready(new int[]{TAKE},new int[]{},false,true)==0);
        check(ready(new int[]{TAKE,TAKE,TAKE,TAKE,TAKE},new int[]{1,2,3,4,5},false,true)==0);
        check(action(TAKE).equals("Take") && action(BUY).equals("Buy") && action(TARGET).equals("Banish"));
        for(int k:new int[]{OWNED,UNAFFORDABLE,LOCKED,DISABLED_TOOL})check(!enabled(k) && action(k).equals("Unavailable"));
        check(ready(new int[]{CHEST_OPEN},new int[]{44},false,true)==44);
        check(ready(new int[]{CHEST_OPEN,CHEST_TAKE},new int[]{44,45},false,true)==0);
        check(ready(new int[]{CHEST_TAKE,CHEST,CHEST_LEAVE},new int[]{48,49,50},false,true)==48);
        check(ready(new int[]{CHEST_TAKE,DISABLED_TOOL},new int[]{51,52},false,true)==51);
        check(ready(new int[]{CHEST_TAKE,TAKE},new int[]{51,52},false,true)==0);
        check(ready(new int[]{CHEST_TAKE},new int[]{51},false,false)==0);
        check(ready(new int[]{},new int[]{},false,true)==0);
        check(ready(new int[]{LEAVE,MICROWAVE,MICROWAVE_LOCKED},new int[]{41,42,43},false,true)==41);
        check(ready(new int[]{ENCOUNTER,ENCOUNTER_LOCKED,DECLINE},new int[]{8,9,10},false,true)==8);
        check(!decision(new int[]{LEAVE}) && !decision(new int[]{MICROWAVE,DECLINE}));
        check(!decision(new int[]{ENCOUNTER,DECLINE,DECLINE}));
        check(!enabled(MICROWAVE_LOCKED) && !enabled(ENCOUNTER_LOCKED));
        // Locked maps, tiers and challenges must not submit their native action.
        for(int k:new int[]{30,31,71,77,SETUP_DETAILS,SETUP_DETAILS_WITH_ART})check(!enabled(k));
        for(int k:new int[]{70,74,75,76,78})check(enabled(k));
        check(titleEntry("Unlocks")==73 && enabled(titleEntry("Unlocks")) && enabled(MENU_BACK));
        check(titleEntry("Shop")==OpenDsShop.OPEN && titleEntry("Character")==-1);
        Confirmation pending=new Confirmation();
        check(!pending.submit(MICROWAVE,1) && !pending.submit(MICROWAVE,2) && pending.submit(MICROWAVE,2));
        check(pending.submit(CHEST,9) && pending.submit(BANISH,10) && pending.submit(CANCEL,11));
        check(!pending.submit(UNLOCK_BUY,16) && !pending.submit(UNLOCK_BUY,17));
        check(pending.submit(UNLOCK_BUY,17) && !pending.active());
        check(!pending.submit(SHOP_BUY,20) && pending.pending(20));
        check(!pending.submit(SHOP_REFUND,21) && !pending.pending(20));
        check(pending.submit(SHOP_REFUND,21) && !pending.pending(21));
        check(!pending.submit(SHOP_BUY,22) && pending.cancel() && !pending.submit(SHOP_BUY,22));
        check(pending.submit(0,23) && !pending.pending(22));
        check(!pending.submit(DISABLED_TOOL,23) && !pending.submit(OWNED,24));
        System.out.println("Offer handoff, Banish, merchant, chest and shop confirmation passed");
    }
}
