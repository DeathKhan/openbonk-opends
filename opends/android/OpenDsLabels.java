// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

/** Display only. The original Unity label and choice token still identify the action. */
final class OpenDsLabels {
    private OpenDsLabels() {}

    // Unity also exposes the level text on each passive pause-screen gear slot.
    // These counters have no action. Gear inspection lives in the Equipment view.
    static boolean inventoryCount(String label) {
        if (label.isEmpty()) return false;
        for (int i=0; i<label.length(); i++) {
            char c=label.charAt(i);
            if (c<'0' || c>'9') return false;
        }
        return true;
    }

    static String choice(String label, boolean upgrade) {
        // TextMesh Pro returns U+E000 + sprite index. In the supported game data
        // the stat-change arrow is sprite 9, outside Alagard's character set.
        String text = label.replace('\ue009', '\u2192');
        if (!upgrade) return text;

        // The level and rarity fields can both contain the same "new" label.
        // Only compare those two fields. A description may repeat a word freely.
        int end = text.indexOf('\n');
        if (end < 0) end = text.length();
        int rarity = text.lastIndexOf("  ", end - 1);
        if (rarity < 2) return text;
        // A three-space separator has two overlapping pairs; it is one field break.
        int lastField = rarity + 2;
        while (rarity > 0 && text.charAt(rarity - 1) == ' ') rarity--;
        int level = text.lastIndexOf("  ", rarity - 2);
        if (level < 0) return text;
        String value = text.substring(level + 2, rarity).trim();
        if (value.isEmpty() || !value.equalsIgnoreCase(text.substring(lastField, end).trim())) return text;
        return text.substring(0, rarity) + text.substring(end);
    }
}
