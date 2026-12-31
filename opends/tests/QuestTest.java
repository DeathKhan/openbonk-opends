// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import java.util.List;

public final class QuestTest {
    private static void check(boolean result) {
        if(!result)throw new AssertionError();
    }
    public static void main(String[] args) {
        String[] ids={"quest/early","done/taken","quest/near","quest/no-count","done/reward","quest/tie"};
        String[] labels={"First    ٢٬٠٠٠ / ١٠٬٠٠٠\nSurvive","Done    Claimed\nAlready collected",
                "Almost    9\u202f000 / 10\u202f000\nDo the thing","Unknown\nNo counter",
                "Reward    Complete\nCollect it","Half    90%\nKeep going"};
        List<OpenDsQuest> rows=OpenDsQuest.dashboard(ids,labels,"quest/early",4);
        check(rows.size()==4 && rows.get(0).id.equals("quest/early") && rows.get(0).fraction==.2);
        check(rows.get(1).ready && rows.get(1).fraction==1);
        check(rows.get(2).name.equals("Almost") && rows.get(2).fraction==.9);
        check(rows.get(3).id.equals("quest/tie")); // Equal progress keeps the game's ordering.
        check(OpenDsQuest.dashboard(ids,labels,"",9).size()==5);
        check(OpenDsQuest.dashboard(new String[0],new String[0],"",4).isEmpty());
        check(OpenDsQuest.fromDetail(ids[3],labels[3]).fraction<0);
        check(OpenDsQuest.fromDetail("done/q","Q    Claimed\nX").claimed);
        OpenDsQuest q=OpenDsQuest.fromChoice(new String[]{"Beat stage 3","1 / 3","","","stage","Mountains","Beat stage 3"},65);
        check(q.name.equals("Mountains") && q.objective.equals("Beat stage 3") && q.fraction==1.0/3);
        q=OpenDsQuest.fromChoice(new String[]{"Beat stage 3","1 / 3","Reward sentinel","","stage","Reward sentinel"},65);
        check(q.name.equals("Beat stage 3") && q.objective.isEmpty());
        q=OpenDsQuest.fromChoice(new String[]{"Beat stage 3","0 / 0"},65);
        check(q.name.equals("Beat stage 3") && q.objective.isEmpty() && q.fraction<0);
        check(OpenDsQuest.fromChoice(new String[]{"Q","??"},66).status.equals("Ready to claim"));
        q=OpenDsQuest.fromChoice(new String[]{"Cross the bridge","1 / 2","","1 Silver","","Cross the bridge","Item"},65);
        check(q.name.equals("Cross the bridge") && q.objective.equals("Item") && q.id.isEmpty() && q.fraction==.5);
        check(OpenDsQuest.fromChoice(new String[]{"Q","4 / 3"},65).fraction==1);
        q=OpenDsQuest.unlockRequirement("Kill 1,000 skeletons (616 / 1,000) · Purchase Sword");
        check(q.fraction==.616 && q.status.equals("616 / 1,000") && q.name.equals("Kill 1,000 skeletons · Purchase Sword"));
        q=OpenDsQuest.unlockRequirement("Complete the stage (Hard)");
        check(q.fraction<0 && q.name.equals("Complete the stage (Hard)"));
        System.out.println("Quest ranking, titles and progress tests passed");
    }
}
