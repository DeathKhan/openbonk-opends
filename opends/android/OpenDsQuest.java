// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import java.util.ArrayList;
import java.util.List;

final class OpenDsQuest {
    final String id, name, objective, status;
    final double fraction;
    final boolean ready, claimed;

    private OpenDsQuest(String id, String name, String objective, String status, boolean ready, boolean claimed) {
        this.id = id;
        this.name = name.isEmpty() ? objective : name;
        this.objective = this.name.equals(objective) ? "" : objective;
        this.status = ready ? "Ready to claim" : claimed ? "Claimed" : status;
        this.ready = ready;
        this.claimed = claimed;
        fraction = ready || claimed ? 1 : progress(status);
    }

    static OpenDsQuest fromDetail(String key, String label) {
        int newline = label.indexOf('\n');
        String heading = newline < 0 ? label : label.substring(0, newline);
        int split = heading.lastIndexOf("    ");
        String name = split < 0 ? heading : heading.substring(0, split).trim();
        String status = split < 0 ? "" : heading.substring(split + 4).trim();
        String objective = newline < 0 ? "" : label.substring(newline + 1).trim();
        return new OpenDsQuest(key, name, objective, status, status.equals("Complete"), status.equals("Claimed"));
    }

    static OpenDsQuest fromChoice(String[] fields, int kind) {
        // An older player supplied the reward's real name in field six for an
        // unfinished quest. Only the current seven-field format separates it.
        String name = fields.length > 5 && (kind != 65 || fields.length > 6) ? fields[5] : "";
        String objective = fields.length > 6 ? fields[6] : fields.length > 0 ? fields[0] : "";
        String status = fields.length > 1 ? fields[1] : "";
        String id = fields.length > 4 ? fields[4] : "";
        return new OpenDsQuest(id, name, objective, status, kind == 66, kind == 67);
    }

    static OpenDsQuest unlockRequirement(String description) {
        int open = description.lastIndexOf(" (");
        int close = open < 0 ? -1 : description.indexOf(')', open + 2);
        if (close > open) {
            String count = description.substring(open + 2, close);
            if (progress(count) >= 0) {
                String text = description.substring(0,open) + description.substring(close + 1);
                return new OpenDsQuest("", text, "", count, false, false);
            }
        }
        return new OpenDsQuest("", description, "", "", false, false);
    }

    private static double count(String digits) {
        double result = 0;
        boolean found = false;
        for (int i = 0; i < digits.length(); i++) {
            char c = digits.charAt(i);
            int digit = Character.digit(c, 10);
            if (digit >= 0) {
                result = result * 10 + digit;
                found = true;
            } else if (!(Character.isSpaceChar(c) || c == ',' || c == '.' || c == '\u066c' || c == '\'' || c == '\u2019')) {
                return -1;
            }
        }
        return found && Double.isFinite(result) ? result : -1;
    }

    private static double progress(String status) {
        int slash = status.indexOf('/');
        boolean percent = status.endsWith("%") || status.endsWith("\u066a");
        if (slash < 0 && !percent) return -1;
        double value = count(status.substring(0, slash < 0 ? status.length() - 1 : slash));
        double target = percent ? 100 : count(status.substring(slash + 1));
        return value < 0 || target <= 0 ? -1 : Math.min(1, value / target);
    }

    static List<OpenDsQuest> dashboard(String[] ids, String[] labels, String tracked, int limit) {
        List<OpenDsQuest> available = new ArrayList<>();
        for (int i = 0; i < ids.length; i++) {
            OpenDsQuest quest = fromDetail(ids[i], labels[i]);
            if (!quest.claimed && (quest.ready || ids[i].startsWith("quest/"))) available.add(quest);
        }
        available.sort((a, b) -> {
            int result = Boolean.compare(b.id.equals(tracked), a.id.equals(tracked));
            if (result == 0) result = Boolean.compare(b.ready, a.ready);
            return result != 0 ? result : Double.compare(b.fraction, a.fraction);
        });
        return available.subList(0, Math.min(limit, available.size()));
    }
}
