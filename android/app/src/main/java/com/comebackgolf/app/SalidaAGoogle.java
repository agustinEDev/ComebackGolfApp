package com.comebackgolf.app;

import android.content.Context;

/**
 * The note that the app has just sent the user to Google's sign-in (see
 * NotaDeSalida for what it guards and how).
 */
final class SalidaAGoogle {

    private static final NotaDeSalida NOTA = new NotaDeSalida("google_sign_in");

    private SalidaAGoogle() {}

    /**
     * The user is leaving for Google now. A new trip replaces the note of the
     * previous one.
     *
     * @param estado the `state` of the sign-in, as the web app sent it to Google
     */
    static void apunta(Context contexto, String estado) {
        NOTA.apunta(contexto, estado);
    }

    /**
     * Spends the note, if this is its return.
     *
     * @param estado the `state` the return brings
     * @return true if the user left for Google less than NotaDeSalida.VIDA_MS ago with
     *     that same `state` (see NotaDeSalida.gasta)
     */
    static boolean gasta(Context contexto, String estado) {
        return NOTA.gasta(contexto, estado);
    }

    /** Removes the note, whatever it says */
    static void olvida(Context contexto) {
        NOTA.olvida(contexto);
    }
}
