package com.comebackgolf.app;

import android.content.Intent;
import android.net.Uri;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The links of the site the app opens (app 1.3, web ADR-020): a share (`/c/<ref>`) or an
 * invite link (`/i/<token>`) of the site the app loads, which the manifest claims as an
 * App Link verified against assetlinks.json. They reach the web app as the route of a
 * tapped notification (AvisoTocado), which it already follows and checks again (web
 * `rutaDeUnAviso`). Never a page load.
 *
 * Any app or page can send this Intent: at worst, a public page of Comeback Golf opens.
 */
final class EnlaceDeLaWeb {

    /**
     * `/c/` or `/i/` and a token: 1 to 128 base64url letters or dots, not starting with a
     * dot (no `.` nor `..`). No %-escape gets through, nor more segments
     */
    private static final Pattern RUTA = Pattern.compile("/([ci])/([A-Za-z0-9_-][A-Za-z0-9._-]{0,127})");

    private EnlaceDeLaWeb() {}

    /**
     * @param intent what the activity was started or resumed with
     * @param servidor the site the app loads (`server.url` of the Capacitor configuration)
     * @return `/c/<ref>` or `/i/<token>`, rebuilt from what was checked, or null if the
     *     Intent is not a VIEW of one of those pages of the site over https (the whole
     *     authority of the site, as written; no user). The query and the fragment are
     *     dropped
     */
    static String de(Intent intent, String servidor) {
        if (intent == null || !Intent.ACTION_VIEW.equals(intent.getAction()) || servidor == null) {
            return null;
        }
        Uri enlace = intent.getData();
        if (enlace == null) {
            return null;
        }
        Uri sitio = Uri.parse(servidor);
        String autoridad = sitio.getEncodedAuthority();
        boolean delSitio =
            "https".equals(sitio.getScheme()) &&
            autoridad != null &&
            !autoridad.isEmpty() &&
            sitio.getUserInfo() == null &&
            "https".equals(enlace.getScheme()) &&
            autoridad.equals(enlace.getEncodedAuthority());
        String camino = enlace.getEncodedPath();
        if (!delSitio || camino == null) {
            return null;
        }
        Matcher pagina = RUTA.matcher(camino);
        if (!pagina.matches()) {
            return null;
        }
        return "/" + pagina.group(1) + "/" + pagina.group(2);
    }
}
