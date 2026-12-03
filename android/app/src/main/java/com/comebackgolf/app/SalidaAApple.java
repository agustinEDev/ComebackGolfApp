package com.comebackgolf.app;

import android.content.Context;

/**
 * The note that the app has just sent the user to Apple's sign-in (see NotaDeSalida
 * for what it guards and how). Its own, apart from Google's: a return from one never
 * spends the wait of the other.
 */
final class SalidaAApple {

    private static final NotaDeSalida NOTA = new NotaDeSalida("apple_sign_in");

    private SalidaAApple() {}

    /**
     * The user is leaving for Apple now. A new trip replaces the note of the
     * previous one.
     *
     * @param estado the `state` of the sign-in, as the web app sent it to Apple
     */
    static void apunta(Context contexto, String estado) {
        NOTA.apunta(contexto, estado);
    }

    /**
     * Spends the note, if this is its return.
     *
     * @param estado the `state` the return brings
     * @return true if the user left for Apple less than NotaDeSalida.VIDA_MS ago with
     *     that same `state`
     */
    static boolean gasta(Context contexto, String estado) {
        return NOTA.gasta(contexto, estado);
    }

    /**
     * Whether a return gets in.
     *
     * @param estado the `state` the return brings. With one, the note is spent if it is
     *     its return (gasta). With none, the API could not check it and only sends an
     *     error (`?error=generic`; VueltaDeApple takes no ticket without a `state`): it
     *     gets in while the note is fresh, so the page shows its error, but it does NOT
     *     spend it. Any app can send that Intent: at most it shows an error page, and
     *     the real return still gets in
     */
    static boolean dejaPasar(Context contexto, String estado) {
        return estado == null ? NOTA.sigueViva(contexto) : NOTA.gasta(contexto, estado);
    }

    /** Removes the note, whatever it says */
    static void olvida(Context contexto) {
        NOTA.olvida(contexto);
    }
}
