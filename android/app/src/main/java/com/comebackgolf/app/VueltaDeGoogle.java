package com.comebackgolf.app;

import android.content.Intent;
import android.net.Uri;
import java.util.regex.Pattern;

/**
 * The return from Google's sign-in, which is the only address the app accepts
 * from outside (web ADR-014).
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
    static final int LARGO_MAXIMO = 4096;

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
        if (intent == null || !Intent.ACTION_VIEW.equals(intent.getAction())) {
            return null;
        }
        Uri vuelta = intent.getData();
        if (vuelta == null || servidor == null) {
            return null;
        }
        Uri sitio = Uri.parse(servidor);
        // The whole authority of the site, with its port if it has one (a development
        // server): comparing hosts would take another port for the same site
        String autoridad = sitio.getEncodedAuthority();
        String consulta = vuelta.getEncodedQuery();
        // The whole authority of the return too: no userinfo, and none of the ways of
        // writing one host so that it reads as another
        boolean esLaNuestra =
            "https".equals(sitio.getScheme()) &&
            autoridad != null &&
            !autoridad.isEmpty() &&
            sitio.getUserInfo() == null &&
            "https".equals(vuelta.getScheme()) &&
            autoridad.equals(vuelta.getEncodedAuthority()) &&
            RUTA.equals(vuelta.getEncodedPath()) &&
            (consulta == null || CONSULTA.matcher(consulta).matches());
        if (!esLaNuestra) {
            return null;
        }
        // Built again from what was checked, so what loads is that site and that path
        // whatever the text of the Intent was; only the query is the sender's. No
        // fragment: nothing of the flow travels in it
        String direccion = new Uri.Builder()
            .scheme("https")
            .encodedAuthority(autoridad)
            .encodedPath(RUTA)
            .encodedQuery(consulta)
            .build()
            .toString();
        return direccion.length() <= LARGO_MAXIMO ? direccion : null;
    }
}
