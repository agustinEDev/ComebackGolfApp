package com.comebackgolf.app;

import android.content.Intent;
import android.net.Uri;
import java.util.regex.Pattern;

/**
 * The return from Google's sign-in, one of the two addresses the app accepts from
 * outside (web ADR-014; the other is Apple's, VueltaDeApple).
 *
 * Google refuses to run inside the WebView, so its page opens in a browser tab and
 * the return comes back through a verified App Link. The address is the app's own:
 * if it claimed the web's `/auth/google/callback`, Android would hand it every
 * return to it, also those of a user signing in from Chrome on the same phone.
 *
 * Any app can send this Intent. So nothing in it is trusted: the page that loads
 * rejects a return whose `state` is not the one that WebView stored, and a code is
 * useless without the PKCE verifier, which never leaves the WebView.
 */
final class VueltaDeGoogle {

    /** The path the manifest claims, and the one the web app asks Google to return to */
    static final String RUTA = "/auth/google/app-callback";

    /** Longer than any real return; an Intent can carry megabytes */
    static final int LARGO_MAXIMO = VueltaAlSitio.LARGO_MAXIMO;

    /**
     * What a query written by Google is made of. An Intent from another app can carry
     * an address that was never parsed from text, with anything in its query: a `#`
     * that would become a fragment, spaces, control characters
     */
    private static final Pattern CONSULTA = Pattern.compile("[A-Za-z0-9%&=._~+/:-]*");

    private VueltaDeGoogle() {}

    /**
     * @param intent what the activity was started or resumed with
     * @param servidor the site the app loads (`server.url` of the Capacitor configuration)
     * @return the address to load in the WebView, or null if the Intent is not a
     *     return from Google to that site
     */
    static String de(Intent intent, String servidor) {
        Uri vuelta = VueltaAlSitio.deLaRuta(intent, servidor, RUTA);
        if (vuelta == null) {
            return null;
        }
        String consulta = vuelta.getEncodedQuery();
        if (consulta != null && !CONSULTA.matcher(consulta).matches()) {
            return null;
        }
        return VueltaAlSitio.direccion(vuelta, RUTA, consulta);
    }
}
