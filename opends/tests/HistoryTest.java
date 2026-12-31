// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

final class HistoryTest {
    private static void check(boolean value) { if (!value) throw new AssertionError(); }
    public static void main(String[] args) {
        OpenDsHistory.Session session=new OpenDsHistory.Session();
        check(session.active()==-1 && session.resultFor("Run ended")==-1);
        session.start(7);
        check(session.active()==7 && session.resultFor("Paused")==-1);
        session.finish();
        check(session.active()==-1 && session.resultFor("Run ended")==7);
        check(session.resultFor("Loading…")==-1);
        check(session.resultFor("Confirm")==-1);
        check(session.resultFor("Run ended")==7);
        check(session.resultFor("Run ended")==7);
        session.finish(); // Next run ended without a sample.
        check(session.resultFor("Run ended")==-1);
        session.start(8);
        session.finish();
        check(session.resultFor("Megabonk")==-1);
        check(session.resultFor("Run ended")==-1);
        session.start(19);
        session.finish();
        check(session.resultFor("Run ended")==19);
        session.start(19); // The oldest item was evicted at the history limit.
        check(session.resultFor("Run ended")==-1 && session.active()==19);
        session.finish();
        check(session.resultFor("Run ended")==19);
        System.out.println("PASS: current run, empty result, covered report and history rollover");
    }
}
