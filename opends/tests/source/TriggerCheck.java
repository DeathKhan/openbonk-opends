package com.megabonk.launcher;

public final class TriggerCheck {
    private static void expect(int got, int want) {
        if (got != want) throw new AssertionError("Expected " + want + ", got " + got);
    }
    public static void main(String[] args) {
        LauncherTriggers t = new LauncherTriggers();
        expect(t.motion(.1f, .57f), 0);
        expect(t.motion(0, .66f), 1);
        expect(t.key(true, true), 0);
        expect(t.motion(0, .4f), 0);
        expect(t.key(true, false), 0);
        expect(t.motion(0, 1), 0);
        expect(t.motion(0, .1f), 0);
        expect(t.key(false, true), -1);
        expect(t.key(false, true), 0);
        expect(t.motion(.8f, 0), 0);
        expect(t.motion(0, 0), 0);
        expect(t.key(false, false), 0);
        expect(t.motion(1, 1), 0);
        expect(t.motion(0, 0), 0);
        expect(t.motion(1, 0), -1);
        expect(t.motion(1, 1), 1);
        expect(LauncherTriggers.next(0, -1, 6), 5);
        expect(LauncherTriggers.next(5, 1, 6), 0);
        System.out.println("Launcher trigger edges, mixed events and wrap passed");
    }
}
