package com.comebackgolf.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Objects;

/**
 * The note that the app has just sent the user to a sign-in page (Google's or
 * Apple's), one per provider (SalidaAGoogle, SalidaAApple).
 *
 * A return is only accepted while its note is fresh, and it is spent by the return
 * that uses it. Without it, any app or any link to the return address could replace
 * the screen the user is on with the callback page: no account at risk, but a
 * half-written form or a round being scored would be lost.
 *
 * The note carries the `state` of that sign-in, and only the return that brings it
 * back spends it. Otherwise a late return from an earlier attempt, or any link sent
 * while the user is away, would use up the wait of the sign-in in flight.
 *
 * It lives in the app's private preferences and not in memory: Android may kill the
 * app while the user is in the browser tab, and the return must still get in.
 */
final class NotaDeSalida {

    /** As long as the web app keeps the secrets of that sign-in */
    static final long VIDA_MS = 10 * 60 * 1000L;

    private static final String CLAVE = "left_at";
    private static final String ESTADO = "state";

    /** The preferences file of this provider's note */
    private final String fichero;

    NotaDeSalida(String fichero) {
        this.fichero = fichero;
    }

    /**
     * The user is leaving now. A new trip replaces the note of the previous one.
     *
     * @param estado the `state` of the sign-in, as the web app sent it
     * @param ahora the time of the device, in ms
     */
    void apunta(Context contexto, String estado, long ahora) {
        preferencias(contexto).edit().putLong(CLAVE, ahora).putString(ESTADO, estado).apply();
    }

    /**
     * Spends the note, if this is its return.
     *
     * @param estado the `state` the return brings
     * @param ahora the time of the device, in ms
     * @return true if the user left less than VIDA_MS ago with that same `state`. A
     *     return with another one leaves the note for its own. An expired note is
     *     removed; one from the future (the clock was moved) does not count.
     */
    boolean gasta(Context contexto, String estado, long ahora) {
        SharedPreferences preferencias = preferencias(contexto);
        long salio = preferencias.getLong(CLAVE, -1);
        // Without a note, `salio` is -1 and `hace` is longer than any life
        long hace = ahora - salio;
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
    void olvida(Context contexto) {
        preferencias(contexto).edit().remove(CLAVE).remove(ESTADO).apply();
    }

    private SharedPreferences preferencias(Context contexto) {
        return contexto.getSharedPreferences(fichero, Context.MODE_PRIVATE);
    }
}
