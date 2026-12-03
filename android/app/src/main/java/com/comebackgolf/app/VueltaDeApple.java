package com.comebackgolf.app;

import android.content.Intent;
import android.net.Uri;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The return from Apple's sign-in (web ADR-016, API ADR-060), the other address the
 * app accepts from outside (the first is Google's, VueltaDeGoogle).
 *
 * Apple's page opens in a browser tab (AppleEnPestanaPlugin) and answers the API with
 * a form; the API seals the code in a ticket and sends the browser, with a 303, to
 * `https://<site>/auth/apple/app-callback?ticket=…&state=…` (or `?error=…&state=…`),
 * which comes back through a verified App Link. The address is the app's own: the
 * web's `/auth/apple/callback` stays in the browser.
 *
 * Any app can send this Intent. So nothing in it is trusted, and only three keys are
 * taken, each once, each with the form the API writes: `ticket` (base64url and dots),
 * `state` (`login|link:<32 hex>.app`) and `error` (lowercase and underscores). Exactly
 * one of `ticket` and `error`, and a `state` with either, except `error=generic`
 * alone (the API could not check the state). Anything else, and the Intent is
 * ignored. The page that loads still rejects a `state` that is not the one that
 * WebView stored, and a ticket is useless without the nonce, which never leaves the
 * WebView.
 */
final class VueltaDeApple {

    /** The path the manifest claims, and the one the API sends the app's returns to */
    static final String RUTA = "/auth/apple/app-callback";

    /** The longest ticket the API seals (its LONGITUD_MAXIMA_DEL_TICKET) */
    static final int LARGO_DEL_TICKET = 2100;

    /** The longest error the API reads (its TOPE_DEL_ERROR) */
    static final int LARGO_DEL_ERROR = 64;

    /** The only return the API writes with no `state` (its ERROR_GENERICO) */
    static final String ERROR_SIN_ESTADO = "generic";

    /** In the order they are written back */
    private static final String[] CLAVES = { "ticket", "error", "state" };

    private static final Map<String, Pattern> FORMAS = new HashMap<>();

    static {
        FORMAS.put("ticket", Pattern.compile("[A-Za-z0-9._-]{1," + LARGO_DEL_TICKET + "}"));
        FORMAS.put("error", Pattern.compile("[a-z_]{1," + LARGO_DEL_ERROR + "}"));
        // Always the app's: the API only sends here a state marked `.app`
        FORMAS.put("state", Pattern.compile("(login|link):[0-9a-f]{32}\\.app"));
    }

    private VueltaDeApple() {}

    /**
     * @param intent what the activity was started or resumed with
     * @param servidor the site the app loads (`server.url` of the Capacitor configuration)
     * @return the address to load in the WebView, rebuilt from the keys it accepted,
     *     or null if the Intent is not a return from Apple to that site
     */
    static String de(Intent intent, String servidor) {
        Uri vuelta = VueltaAlSitio.deLaRuta(intent, servidor, RUTA);
        if (vuelta == null) {
            return null;
        }
        String consulta = vuelta.getEncodedQuery();
        // Measured before it is split: an Intent can carry megabytes
        if (consulta == null || consulta.length() > VueltaAlSitio.LARGO_MAXIMO) {
            return null;
        }
        Map<String, String> valores = new HashMap<>();
        for (String par : consulta.split("&", -1)) {
            int igual = par.indexOf('=');
            if (igual < 0) {
                return null;
            }
            // The key as written: an escaped one is not one of ours
            String clave = par.substring(0, igual);
            String valor = Uri.decode(par.substring(igual + 1));
            Pattern forma = FORMAS.get(clave);
            if (forma == null || valores.containsKey(clave) || !forma.matcher(valor).matches()) {
                return null;
            }
            valores.put(clave, valor);
        }
        if (valores.containsKey("ticket") == valores.containsKey("error")) {
            return null;
        }
        // A ticket always comes with its state; without one, only the error the API
        // writes when it could not check the state
        if (!valores.containsKey("state") && !ERROR_SIN_ESTADO.equals(valores.get("error"))) {
            return null;
        }
        // Written again by the app, escaped: only what was checked reaches the page
        Uri.Builder limpia = new Uri.Builder();
        for (String clave : CLAVES) {
            if (valores.containsKey(clave)) {
                limpia.appendQueryParameter(clave, valores.get(clave));
            }
        }
        return VueltaAlSitio.direccion(vuelta, RUTA, limpia.build().getEncodedQuery());
    }
}
