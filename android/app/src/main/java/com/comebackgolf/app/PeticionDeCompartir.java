package com.comebackgolf.app;

import android.net.Uri;
import android.util.Base64;
import java.util.Arrays;
import java.util.regex.Pattern;
import org.json.JSONObject;

/**
 * What `CompartirDelMovil.comparte` takes from the web app (app 1.3, web ADR-020), as on
 * iOS (ReglasNativas `Compartir`): only the link of a share of the site, a message of at
 * most 1000 characters and, if any, a PNG of at most 3 MB. Anything else is refused, and
 * the web app offers the link by hand.
 */
final class PeticionDeCompartir {

    /** The longest message taken (the web app's are far shorter) */
    static final int LARGO_MAXIMO_DEL_MENSAJE = 1000;

    /** The largest image taken, once decoded (the web app's limit too) */
    static final int TOPE_DE_LA_IMAGEN = 3 * 1024 * 1024;

    /** The longest base64 that can decode to TOPE_DE_LA_IMAGEN: checked before decoding */
    static final int LARGO_MAXIMO_EN_BASE64 = (TOPE_DE_LA_IMAGEN + 2) / 3 * 4;

    /** The first bytes of every PNG */
    private static final byte[] FIRMA_PNG = { (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A };

    /** The path of a share: `/c/` and its reference, the web's shape */
    private static final Pattern CAMINO = Pattern.compile("/c/" + EnlaceDeLaWeb.FORMA_DEL_COMPARTIDO);

    /** Strict base64: whole groups of four of its alphabet, padding only at the end */
    private static final Pattern BASE64 = Pattern.compile("(?:[A-Za-z0-9+/]{4})*(?:[A-Za-z0-9+/]{2}==|[A-Za-z0-9+/]{3}=)?");

    /** The PNG, or null to share only the text */
    final byte[] imagen;
    /** «message link» */
    final String texto;

    private PeticionDeCompartir(byte[] imagen, String texto) {
        this.imagen = imagen;
        this.texto = texto;
    }

    /**
     * @param imagen the PNG in base64 with no prefix; null or JSON null for none
     * @param mensaje the text, without the link
     * @param url the link of the share: exactly `https://<site>/c/<reference>`
     * @param servidor the site the app loads (`server.url`)
     * @return what to share, or null if anything is not what the web app sends
     */
    static PeticionDeCompartir de(Object imagen, Object mensaje, Object url, String servidor) {
        String enlace = enlaceDeUnCompartido(url, servidor);
        if (enlace == null || !(mensaje instanceof String)) {
            return null;
        }
        String texto = (String) mensaje;
        if (texto.isEmpty() || texto.codePointCount(0, texto.length()) > LARGO_MAXIMO_DEL_MENSAJE) {
            return null;
        }
        // With the link rebuilt from what was checked, never the text received
        texto = texto + " " + enlace;
        if (imagen == null || imagen == JSONObject.NULL) {
            return new PeticionDeCompartir(null, texto);
        }
        if (!(imagen instanceof String)) {
            return null;
        }
        String enBase64 = (String) imagen;
        if (enBase64.length() > LARGO_MAXIMO_EN_BASE64 || !BASE64.matcher(enBase64).matches()) {
            return null;
        }
        byte[] png;
        try {
            png = Base64.decode(enBase64, Base64.NO_WRAP);
        } catch (IllegalArgumentException noEsBase64) {
            return null;
        }
        if (png.length > TOPE_DE_LA_IMAGEN || png.length < FIRMA_PNG.length) {
            return null;
        }
        if (!Arrays.equals(Arrays.copyOf(png, FIRMA_PNG.length), FIRMA_PNG)) {
            return null;
        }
        return new PeticionDeCompartir(png, texto);
    }

    /**
     * The link of a share of the site, rebuilt: https, the site's host alone in any case
     * (as EnlaceDeLaWeb), no query, no fragment, the path exactly `/c/<reference>`
     */
    private static String enlaceDeUnCompartido(Object url, String servidor) {
        String host = VueltaAlSitio.hostSolo(servidor);
        if (!(url instanceof String) || host == null) {
            return null;
        }
        Uri enlace = Uri.parse((String) url);
        String autoridad = enlace.getEncodedAuthority();
        String camino = enlace.getEncodedPath();
        boolean vale =
            "https".equals(enlace.getScheme()) &&
            autoridad != null &&
            autoridad.equalsIgnoreCase(host) &&
            enlace.getEncodedQuery() == null &&
            enlace.getEncodedFragment() == null &&
            camino != null &&
            CAMINO.matcher(camino).matches();
        return vale ? "https://" + host + camino : null;
    }
}
