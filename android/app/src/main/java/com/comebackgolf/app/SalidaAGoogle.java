package com.comebackgolf.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * The note that the app has just sent the user to Google's sign-in.
 *
 * A return from Google is only accepted while this note is fresh, and it is spent
 * by the return that uses it. Without it, any app or any link to the return address
 * could replace the screen the user is on with the callback page: no account at
 * risk, but a half-written form or a round being scored would be lost.
 *
 * The note carries the `state` of that sign-in, and only the return that brings it
 * back spends it. Otherwise a late return from an earlier attempt, or any link sent
 * while the user is at Google, would use up the wait of the sign-in in flight.
 *
 * It lives in the app's private preferences and not in memory: Android may kill the
 * app while the user is in the browser tab, and the return must still get in.
 */
final class SalidaAGoogle {

    /** As long as the web app keeps the secrets of that sign-in */
    static final long VIDA_MS = 10 * 60 * 1000L;

    private static final String FICHERO = "google_sign_in";
    private static final String CLAVE = "left_at";
    private static final String ESTADO = "state";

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
        preferencias(contexto).edit().putLong(CLAVE, reloj.getAsLong()).putString(ESTADO, estado).apply();
    }

    /**
     * Spends the note, if this is its return.
     *
     * @param estado the `state` the return brings
     * @return true if the user left for Google less than VIDA_MS ago with that same
     *     `state`. A return with another one leaves the note for its own. An expired
     *     note is removed; one from the future (the clock was moved) does not count.
     */
    static boolean gasta(Context contexto, String estado) {
        SharedPreferences preferencias = preferencias(contexto);
        long salio = preferencias.getLong(CLAVE, -1);
        // Without a note, `salio` is -1 and `hace` is longer than any life
        long hace = reloj.getAsLong() - salio;
        if (hace < 0 || hace > VIDA_MS) {
            olvida(contexto);
            return false;
        }
        if (!Objects.equals(preferencias.getString(ESTADO, null), estado)) {
            return false;
        }
        olvida(contexto);
        return true;
    }

    /** Removes the note, whatever it says */
    static void olvida(Context contexto) {
        preferencias(contexto).edit().remove(CLAVE).remove(ESTADO).apply();
    }

    private static SharedPreferences preferencias(Context contexto) {
        return contexto.getSharedPreferences(FICHERO, Context.MODE_PRIVATE);
    }
}
