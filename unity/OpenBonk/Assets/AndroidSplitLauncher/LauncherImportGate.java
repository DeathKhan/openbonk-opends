package com.megabonk.launcher;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Process-local reservation held from picker result until import worker exits. */
final class LauncherImportGate {
    enum Mode {
        EMBEDDED, PREPARED, CONVERT;

        static Mode of(boolean embedded, boolean canConvert) {
            return embedded ? EMBEDDED : canConvert ? CONVERT : PREPARED;
        }

        String zipLabel(boolean es) {
            if (this == CONVERT) return es ? "ZIP de archivos de Megabonk" : "Megabonk game files ZIP";
            return es ? "Poner ZIP de Megabonk en cola" : "Queue Megabonk ZIP";
        }

        String help(boolean es) {
            String setup;
            if (this == EMBEDDED) setup = es ? "Esta versión ya incluye los datos del juego." : "This version includes the game data.";
            else {
                setup = es ? "Importar datos Android preparados: elegí OpenBonk-data.zip o el archivo OBB compatible con esta versión."
                    : "Import prepared Android data: choose OpenBonk-data.zip or the matching OBB for this version.";
                if (this == CONVERT) setup = (es
                    ? "En DroidDeck, terminá de descargar Megabonk y autorizá la carpeta Megabonk_Data. También podés elegir un ZIP de esa carpeta. Dejá espacio libre para la conversión."
                    : "Finish downloading Megabonk in DroidDeck, then grant access to Megabonk_Data. You can also select a ZIP of that folder. Leave space for the converted files.") + "\n\n" + setup;
            }
            if (this != CONVERT) setup += es
                ? "\n\nEl ZIP de Megabonk agrega textos y texturas al jugar. Por sí solo no instala el juego."
                : "\n\nQueue Megabonk ZIP adds text and textures the next time you play. The ZIP alone cannot install the game.";
            return setup + (es ? "\n\nExportá tu perfil para guardar el progreso en un ZIP. Importá ese ZIP para restaurarlo."
                : "\n\nExport your profile to back up your progress in a ZIP. Import that ZIP to restore your progress.");
        }
    }

    private boolean busy;
    private long generation;
    private String stage;
    private String steamFailure;
    private String profileFailure;
    private String modImported;
    private String modFailure;
    private boolean modRestoration;
    private boolean modRecoveryNotice;
    private boolean profileRecoveryNotice;

    synchronized boolean begin() {
        if (busy) return false;
        busy = true;
        stage = null;
        steamFailure = null;
        profileFailure = null;
        modImported = null;
        modFailure = null;
        modRestoration = false;
        modRecoveryNotice = false;
        profileRecoveryNotice = false;
        generation++;
        return true;
    }

    synchronized boolean isBusy() { return busy; }
    synchronized long generation() { return generation; }
    synchronized void stage(String value) { if (busy) stage = value; }
    synchronized String stage() { return busy ? stage : null; }
    synchronized void steamFailure(String value) { if (busy) steamFailure = value; }
    synchronized String steamFailure() { return steamFailure; }
    synchronized void profileFailure(String value) { if (busy) profileFailure = value; }
    synchronized String profileFailure() { return profileFailure; }
    synchronized void modResult(String id, String failure, boolean restoration) { if (busy) { modImported = id; modFailure = failure; modRestoration = restoration; } }
    synchronized String modImported() { return modImported; }
    synchronized String modFailure() { return modFailure; }
    synchronized boolean modRestoration() { return modRestoration; }
    synchronized void clearModResult() { modImported = null; modFailure = null; modRestoration = false; }
    synchronized void noteModRecovery() { modRecoveryNotice = true; }
    synchronized boolean hasModRecoveryNotice() { return modRecoveryNotice; }
    synchronized void noteProfileRecovery() { profileRecoveryNotice = true; }
    synchronized boolean hasProfileRecoveryNotice() { return profileRecoveryNotice; }

    synchronized void awaitIdle() throws InterruptedException {
        while (busy) wait();
    }

    void runReserved(Supplier<Runnable> work, Consumer<Runnable> deliver) {
        final Runnable completion;
        try { completion = work.get(); }
        finally { finish(); }
        if (completion != null) deliver.accept(completion);
    }

    synchronized void finish() {
        if (!busy) throw new IllegalStateException("no import in progress");
        busy = false;
        stage = null;
        notifyAll();
    }
}
