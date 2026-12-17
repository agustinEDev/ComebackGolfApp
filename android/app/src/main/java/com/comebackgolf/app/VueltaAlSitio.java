package com.comebackgolf.app;

import android.content.Intent;
import android.net.Uri;

/**
 * What every return from a sign-in must be, whoever the provider (VueltaDeGoogle,
 * VueltaDeApple): a VIEW of `https`, the whole authority of the site the app loads
 * and the app's own return path, compared as written. What its query may carry is
 * each provider's.
 */
final class VueltaAlSitio {

    /** Longer than any real return; an Intent can carry megabytes */
    static final int LARGO_MAXIMO = 4096;

    private VueltaAlSitio() {}

    /**
     * @param intent what the activity was started or resumed with
     * @param servidor the site the app loads (`server.url` of the Capacitor configuration)
     * @param ruta the return path the manifest claims for that provider
     * @return the address of the Intent, or null if it is not a VIEW of that path of
     *     that site
     */
    static Uri deLaRuta(Intent intent, String servidor, String ruta) {
        if (intent == null || !Intent.ACTION_VIEW.equals(intent.getAction())) {
            return null;
        }
        Uri vuelta = intent.getData();
        Uri sitio = sitioHttps(servidor);
        if (vuelta == null || sitio == null) {
            return null;
        }
        // The whole authority of the site, with its port if it has one (a development
        // server): comparing hosts would take another port for the same site
        String autoridad = sitio.getEncodedAuthority();
        // The whole authority of the return too: no userinfo, and none of the ways of
        // writing one host so that it reads as another
        boolean esLaNuestra =
            "https".equals(vuelta.getScheme()) &&
            autoridad.equals(vuelta.getEncodedAuthority()) &&
            ruta.equals(vuelta.getEncodedPath());
        return esLaNuestra ? vuelta : null;
    }

    /**
     * The site the app loads, if it is one the app takes links of: `https`, an
     * authority and no userinfo (also EnlaceDeLaWeb).
     *
     * @param servidor `server.url` of the Capacitor configuration
     * @return the site, or null
     */
    static Uri sitioHttps(String servidor) {
        if (servidor == null) {
            return null;
        }
        Uri sitio = Uri.parse(servidor);
        String autoridad = sitio.getEncodedAuthority();
        boolean vale =
            "https".equals(sitio.getScheme()) && autoridad != null && !autoridad.isEmpty() && sitio.getUserInfo() == null;
        return vale ? sitio : null;
    }

    /**
     * The site's host, if its authority is the host alone: no user and no port of any
     * kind (`getPort` reads -1 for an empty or overflowing one, so it is not trusted).
     * What the links and the share sheet take (EnlaceDeLaWeb, PeticionDeCompartir).
     *
     * @param servidor `server.url` of the Capacitor configuration
     * @return the host, or null
     */
    static String hostSolo(String servidor) {
        Uri sitio = sitioHttps(servidor);
        if (sitio == null) {
            return null;
        }
        String host = sitio.getHost();
        return host != null && host.equals(sitio.getEncodedAuthority()) ? host : null;
    }

    /**
     * Built again from what was checked, so what loads is that site and that path
     * whatever the text of the Intent was; only the query is the sender's. No
     * fragment: nothing of the flow travels in it.
     *
     * @param vuelta an address deLaRuta accepted
     * @param consulta the query to load, already checked by the provider; null for none
     * @return the address to load, or null if it is longer than LARGO_MAXIMO
     */
    static String direccion(Uri vuelta, String ruta, String consulta) {
        String direccion = new Uri.Builder()
            .scheme("https")
            .encodedAuthority(vuelta.getEncodedAuthority())
            .encodedPath(ruta)
            .encodedQuery(consulta)
            .build()
            .toString();
        return direccion.length() <= LARGO_MAXIMO ? direccion : null;
    }
}
