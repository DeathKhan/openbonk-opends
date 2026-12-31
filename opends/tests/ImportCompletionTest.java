// SPDX-License-Identifier: GPL-3.0-or-later
package com.megabonk.launcher;

public final class ImportCompletionTest {
    private static void require(boolean value) {
        if (!value) throw new AssertionError();
    }

    public static void main(String[] args) {
        LauncherImportGate gate = new LauncherImportGate();
        require(gate.begin());
        long inspection = gate.generation();
        gate.runReserved(() -> {
            require(gate.isBusy());
            return () -> {
                // Android may deliver the dialog immediately and the player may confirm it.
                require(gate.begin());
                require(gate.generation() == inspection + 1);
            };
        }, Runnable::run);
        require(gate.isBusy());
        gate.runReserved(() -> null, ignored -> { throw new AssertionError(); });
        require(!gate.isBusy());

        require(gate.begin());
        try {
            gate.runReserved(() -> { throw new IllegalArgumentException(); },
                    ignored -> { throw new AssertionError(); });
            throw new AssertionError();
        } catch (IllegalArgumentException expected) {
            require(!gate.isBusy());
        }
        System.out.println("Import worker releases its reservation before the next dialog action");
    }
}
