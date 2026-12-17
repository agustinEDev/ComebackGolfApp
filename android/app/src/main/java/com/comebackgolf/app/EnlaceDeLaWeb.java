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

    /** A share's reference: the web's CompartidoToken.js (and the Worker's, and iOS) */
    static final String FORMA_DEL_COMPARTIDO = "[A-Za-z0-9_-]{32}";

    /** An invite link's token: the web's InviteLinkToken.js (and the Worker's, and iOS) */
    static final String FORMA_DE_LA_INVITACION = "[A-Za-z0-9_-]{22}\\.[A-Za-z0-9_-]{22}";

    /** `/c/` or `/i/` and a token of the exact shape of its page; one trailing slash */
    private static final Pattern RUTA = Pattern.compile(
        "/(?:(c)/(" + FORMA_DEL_COMPARTIDO + ")|(i)/(" + FORMA_DE_LA_INVITACION + "))/?"
    );

    private EnlaceDeLaWeb() {}

    /**
     * A claimed link this refuses leaves the app where it is (DECISIÓN, 17 Dec 2026):
     * sending it to the browser could loop with the App Link.
     *
     * @param intent what the activity was started or resumed with
     * @param servidor the site the app loads (`server.url` of the Capacitor configuration)
     * @return `/c/<ref>` or `/i/<token>`, rebuilt from what was checked, or null if the
     *     Intent is not a VIEW of one of those pages of the site: `https`, an authority
     *     that is the site's host alone, in any case (hosts have none): no user and no
     *     port, not even `:443`, an empty or an overflowing one, as on iOS (a site with a
     *     port, a development server, takes no links). One trailing slash,
     *     the query and the fragment are dropped
     */
    static String de(Intent intent, String servidor) {
        if (intent == null || !Intent.ACTION_VIEW.equals(intent.getAction())) {
            return null;
        }
        Uri enlace = intent.getData();
        Uri sitio = VueltaAlSitio.sitioHttps(servidor);
        if (enlace == null || sitio == null) {
            return null;
        }
        // Both authorities are the host alone, compared as written but for its case: no
        // user and no port of any kind (`getPort` reads -1 for an empty, overflowing or
        // unreadable one, so it is not trusted)
        String host = sitio.getHost();
        if (host == null || !host.equals(sitio.getEncodedAuthority())) {
            return null;
        }
        String autoridad = enlace.getEncodedAuthority();
        boolean delSitio = "https".equals(enlace.getScheme()) && autoridad != null && autoridad.equalsIgnoreCase(host);
        String camino = enlace.getEncodedPath();
        if (!delSitio || camino == null) {
            return null;
        }
        Matcher pagina = RUTA.matcher(camino);
        if (!pagina.matches()) {
            return null;
        }
        return pagina.group(1) != null ? "/c/" + pagina.group(2) : "/i/" + pagina.group(4);
    }
}
