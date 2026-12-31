// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

public final class LabelsTest {
    private static void expect(String original, boolean upgrade, String expected) {
        String actual = OpenDsLabels.choice(original, upgrade);
        if (!actual.equals(expected)) throw new AssertionError(actual + " != " + expected);
    }
    public static void main(String[] args) {
        expect("Staff  LVL 1  Common\nCount: 1 \ue009 2\nSpeed: 0.5 \ue009 0.6", true,
               "Staff  LVL 1  Common\nCount: 1 → 2\nSpeed: 0.5 → 0.6");
        expect("Golden Tome  NEW  New\nGold: 0% \ue009 12%", true, "Golden Tome  NEW\nGold: 0% → 12%");
        expect("Tome  Nuevo  NUEVO", true, "Tome  Nuevo");
        expect("Tome  NEW  New", false, "Tome  NEW  New");
        expect("Tome  New\n1  2  2", true, "Tome  New\n1  2  2");
        expect("Item \ue00a  4", false, "Item \ue00a  4");
        expect("Sword   Lv 2\nMore damage", true, "Sword   Lv 2\nMore damage");
        expect("Staff   New    NEW\nDescription", true, "Staff   New\nDescription");
        expect("A   ", true, "A   ");
        for (int n=2;n<=20;n++) {
            String single="Sword"+new String(new char[n]).replace('\0',' ')+"Level 2";
            expect(single,true,single);
        }
        expect("", true, "");
        if (!OpenDsLabels.inventoryCount("2") || !OpenDsLabels.inventoryCount("12") ||
                OpenDsLabels.inventoryCount("Tier 2") || OpenDsLabels.inventoryCount(""))
            throw new AssertionError("Only plain pause inventory counts should be skipped");
        System.out.println("PASS: inline upgrade arrows and distinct offer fields");
    }
}
