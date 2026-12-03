package com.comebackgolf.app;

import android.content.Context;
import java.util.function.LongSupplier;

/**
 * The note that the app has just sent the user to Apple's sign-in (see NotaDeSalida
 * for what it guards and how). Its own, apart from Google's: a return from one never
 * spends the wait of the other.
 */
final class SalidaAApple {

    private static final NotaDeSalida NOTA = new NotaDeSalida("apple_sign_in");

    /** The time of the device; the tests put their own */
    static LongSupplier reloj = System::currentTimeMillis;

    private SalidaAApple() {}

    /**
     * The user is leaving for Apple now. A new trip replaces the note of the
     * previous one.
     *
     * @param estado the `state` of the sign-in, as the web app sent it to Apple
     */
    static void apunta(Context contexto, String estado) {
        NOTA.apunta(contexto, estado, reloj.getAsLong());
    }

    /**
     * Spends the note, if this is its return.
     *
     * @param estado the `state` the return brings
     * @return true if the user left for Apple less than NotaDeSalida.VIDA_MS ago with
     *     that same `state`
     */
    static boolean gasta(Context contexto, String estado) {
        return NOTA.gasta(contexto, estado, reloj.getAsLong());
    }

    /** Removes the note, whatever it says */
    static void olvida(Context contexto) {
        NOTA.olvida(contexto);
    }
}
