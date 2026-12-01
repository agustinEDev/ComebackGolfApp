package com.comebackgolf.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.function.LongSupplier;

/**
 * The note that the app has just sent the user to Google's sign-in.
 *
 * A return from Google is only accepted while this note is fresh, and it is spent
 * by the return that uses it. Without it, any app or any link to the return address
 * could replace the screen the user is on with the callback page: no account at
 * risk, but a half-written form or a round being scored would be lost.
 *
 * It lives in the app's private preferences and not in memory: Android may kill the
 * app while the user is in the browser tab, and the return must still get in.
 */
final class SalidaAGoogle {

    /** As long as the web app keeps the secrets of that sign-in */
    static final long VIDA_MS = 10 * 60 * 1000L;

    private static final String FICHERO = "google_sign_in";
    private static final String CLAVE = "left_at";

    /** The time of the device; the tests put their own */
    static LongSupplier reloj = System::currentTimeMillis;

    private SalidaAGoogle() {}

    /** The user is leaving for Google now. A new trip replaces the note of the previous one. */
    static void apunta(Context contexto) {
        preferencias(contexto).edit().putLong(CLAVE, reloj.getAsLong()).apply();
    }

    /**
     * Spends the note.
     *
     * @return true if the user left for Google less than VIDA_MS ago. A note from
     *     the future (the clock was moved) does not count.
     */
    static boolean gasta(Context contexto) {
        SharedPreferences preferencias = preferencias(contexto);
        long salio = preferencias.getLong(CLAVE, -1);
        preferencias.edit().remove(CLAVE).apply();
        long hace = reloj.getAsLong() - salio;
        // Without a note, `salio` is -1 and `hace` is longer than any life
        return hace >= 0 && hace <= VIDA_MS;
    }

    private static SharedPreferences preferencias(Context contexto) {
        return contexto.getSharedPreferences(FICHERO, Context.MODE_PRIVATE);
    }
}
