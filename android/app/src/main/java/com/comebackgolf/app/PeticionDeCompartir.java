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

    private static final Pattern REFERENCIA = Pattern.compile(EnlaceDeLaWeb.FORMA_DEL_COMPARTIDO);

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
        if (!(url instanceof String) || !esElEnlaceDeUnCompartido((String) url, servidor)) {
            return null;
        }
        if (!(mensaje instanceof String)) {
            return null;
        }
        String texto = (String) mensaje;
        if (texto.isEmpty() || texto.codePointCount(0, texto.length()) > LARGO_MAXIMO_DEL_MENSAJE) {
            return null;
        }
        texto = texto + " " + url;
        if (imagen == null || imagen == JSONObject.NULL) {
            return new PeticionDeCompartir(null, texto);
        }
        if (!(imagen instanceof String) || ((String) imagen).length() > LARGO_MAXIMO_EN_BASE64) {
            return null;
        }
        byte[] png;
        try {
            png = Base64.decode((String) imagen, Base64.NO_WRAP);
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

    /** The site's host alone as its authority (no user, no port), as EnlaceDeLaWeb */
    private static boolean esElEnlaceDeUnCompartido(String url, String servidor) {
        Uri sitio = VueltaAlSitio.sitioHttps(servidor);
        if (sitio == null || sitio.getHost() == null || !sitio.getHost().equals(sitio.getEncodedAuthority())) {
            return false;
        }
        String prefijo = "https://" + sitio.getHost() + "/c/";
        return url.startsWith(prefijo) && REFERENCIA.matcher(url.substring(prefijo.length())).matches();
    }
}
