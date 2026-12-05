package com.comebackgolf.app;

import android.content.Intent;
import android.os.Bundle;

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

    /** The route of the tapped notification, or null if this Intent is not a tap. */
    @SuppressWarnings("deprecation") // Bundle.get: the value may be of any type
    static String de(Intent intent) {
        if (intent == null || (intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) {
            return null;
        }
        Bundle extras = intent.getExtras();
        if (extras == null) {
            return null;
        }
        Object ruta = extras.get(RUTA);
        return esRuta(ruta) ? (String) ruta : null;
    }

    /**
     * A path of the site: a string that starts with one `/` (`//` is another host for a
     * router) and has no `\` (which browsers read as `/`). The web app checks the rest.
     */
    static boolean esRuta(Object valor) {
        if (!(valor instanceof String)) {
            return false;
        }
        String ruta = (String) valor;
        return ruta.startsWith("/") && !ruta.startsWith("//") && ruta.indexOf('\\') < 0;
    }
}
