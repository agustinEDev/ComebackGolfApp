package com.comebackgolf.app;

import android.content.Intent;

/**
 * The screen a tapped notification opens (web ADR-018): `data.route` of the API's
 * message, which reaches the activity as the extra `route` of the Intent, both when
 * the system shows the notification (app in the background) and when the app shows it
 * (ServicioDeAvisos, app open).
 *
 * The activity is exported, so any app can send it an Intent with that extra. The
 * route is only a path of the site, which the web app checks again (a route of its
 * router, never a sign-in or single-use page): at worst another app opens a screen of
 * Comeback Golf. Replays from the recent apps are ignored: they would open the screen
 * of an old notification again.
 */
final class AvisoTocado {

    static final String RUTA = "route";

    private AvisoTocado() {}

    /** The longest route taken: longer than any path of the site. */
    static final int LARGO_MAXIMO = 512;

    /**
     * The route of the tapped notification, or null if this Intent is not a tap. A link
     * (a VIEW with an address: a share, an invite link or a sign-in return) is never a
     * tap, whatever its extras: the link wins, and its `route` extra is not even read.
     */
    static String de(Intent intent) {
        if (intent == null || (intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) {
            return null;
        }
        if (Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            return null;
        }
        String ruta;
        try {
            ruta = intent.getStringExtra(RUTA);
        } catch (RuntimeException extrasAjenos) {
            // Any app can send a Parcelable or Serializable of its own, which this app
            // cannot unparcel (BadParcelableException): not a tap, and never a crash
            return null;
        }
        return esRuta(ruta) ? ruta : null;
    }

    /**
     * A path of the site, the one check of a route on Android: one leading `/` (`//` is
     * another host for a router), no `\` (which browsers read as `/`), no control
     * characters, and at most 512 characters. The web app checks the rest.
     */
    static boolean esRuta(String ruta) {
        if (ruta == null || ruta.length() > LARGO_MAXIMO || !ruta.startsWith("/") || ruta.startsWith("//")) {
            return false;
        }
        for (int i = 0; i < ruta.length(); i++) {
            char letra = ruta.charAt(i);
            if (letra == '\\' || letra < 0x20 || letra == 0x7f) {
                return false;
            }
        }
        return true;
    }
}
