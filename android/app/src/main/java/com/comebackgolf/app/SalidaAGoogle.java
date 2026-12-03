package com.comebackgolf.app;

import android.content.Context;
import java.util.function.LongSupplier;

/**
 * The note that the app has just sent the user to Google's sign-in (see
 * NotaDeSalida for what it guards and how).
 */
final class SalidaAGoogle {

    /** As long as the web app keeps the secrets of that sign-in */
    static final long VIDA_MS = NotaDeSalida.VIDA_MS;

    private static final NotaDeSalida NOTA = new NotaDeSalida("google_sign_in");

    /** The time of the device; the tests put their own */
    static LongSupplier reloj = System::currentTimeMillis;

    private SalidaAGoogle() {}

    /**
     * The user is leaving for Google now. A new trip replaces the note of the
     * previous one.
     *
     * @param estado the `state` of the sign-in, as the web app sent it to Google
     */
    static void apunta(Context contexto, String estado) {
        NOTA.apunta(contexto, estado, reloj.getAsLong());
    }

    /**
     * Spends the note, if this is its return.
     *
     * @param estado the `state` the return brings
     * @return true if the user left for Google less than VIDA_MS ago with that same
     *     `state` (see NotaDeSalida.gasta)
     */
    static boolean gasta(Context contexto, String estado) {
        return NOTA.gasta(contexto, estado, reloj.getAsLong());
    }

    /** Removes the note, whatever it says */
    static void olvida(Context contexto) {
        NOTA.olvida(contexto);
    }
}
