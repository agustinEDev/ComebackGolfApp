package com.comebackgolf.app;

import android.net.Uri;
import com.getcapacitor.Plugin;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

/**
 * Opens Apple's sign-in page in a Custom Tab (PestanaDelNavegador), as Google's
 * (web ADR-016, API ADR-060). The web app keeps doing
 * `location.href = https://appleid.apple.com/auth/authorize?…`; Apple answers the API
 * with a form, and the API sends the tab to the app's return (VueltaDeApple).
 *
 * Apple's sign-in is kept out of the WebView: an embedded web view is no place for a
 * provider's sign-in page (RFC 8252), where the person cannot tell that it is Apple's.
 * Every navigation to it that Android reports to the app (`/auth` and anything under
 * it on `appleid.apple.com`, however the host or the path is written) is taken here
 * and never handed back to Capacitor, whatever the configuration says. Android does
 * not report form posts (a POST navigation never reaches `shouldOverrideLoad`, nor
 * Capacitor): the web app never posts there, and the site's `form-action 'self'`
 * (its Content-Security-Policy) keeps its pages from doing it. What it reports:
 *
 *   - its authorization, written as the web app writes it: a Custom Tab, or the
 *     default browser if no browser shows Custom Tabs;
 *   - anything else of it (a look-alike authority, http, another path under /auth):
 *     refused, nothing opens. The web app never goes there.
 *
 * Any other page of that host (the account pages) is left to Capacitor, which sends
 * it to the browser. It has no methods of its own: JavaScript reaches nothing here but
 * what every Capacitor plugin inherits (listeners and permissions, of which it has
 * none).
 */
@CapacitorPlugin(name = "AppleEnPestana")
public class AppleEnPestanaPlugin extends Plugin {

    private static final String APPLE = "appleid.apple.com";
    private static final String ENTRADA = "/auth";
    private static final String AUTORIZACION = "/auth/authorize";

    /**
     * @return true for every address of Apple's sign-in (opened outside the WebView,
     *     or refused); null for anything else, which Capacitor decides. Navigations
     *     Android does not report (form posts) never get here
     */
    @Override
    public Boolean shouldOverrideLoad(Uri url) {
        if (!esLaEntradaDeApple(url)) {
            return null;
        }
        if (esLaAutorizacion(url)) {
            // From here a return is expected, whoever ends up opening the page
            SalidaAApple.apunta(getContext(), url.getQueryParameter("state"));
            if (!PestanaDelNavegador.abre(getActivity(), url) && !PestanaDelNavegador.enElNavegador(getActivity(), url)) {
                // Nothing opened: no return is coming, and the page gets its button
                // back. Never Capacitor's way, which could show a chooser
                SalidaAApple.olvida(getContext());
                getBridge().getWebView().evaluateJavascript(PestanaDelNavegador.DE_QUE_VOLVIO, null);
            }
        }
        return true;
    }

    /** Apple's authorization exactly as the web app writes it: no userinfo, no port */
    static boolean esLaAutorizacion(Uri url) {
        return (
            "https".equals(url.getScheme()) &&
            APPLE.equals(url.getEncodedAuthority()) &&
            AUTORIZACION.equals(url.getEncodedPath())
        );
    }

    /**
     * Apple's sign-in, however it is written: the host in any case, with a final dot,
     * userinfo or a port, any scheme; `/auth` or under it, however the path is written.
     */
    static boolean esLaEntradaDeApple(Uri url) {
        if (url == null || url.getHost() == null) {
            return false;
        }
        String host = url.getHost().toLowerCase(Locale.ROOT);
        while (host.endsWith(".")) {
            host = host.substring(0, host.length() - 1);
        }
        if (!APPLE.equals(host)) {
            return false;
        }
        String ruta = sinPuntos(url.getPath());
        return ENTRADA.equals(ruta) || ruta.startsWith(ENTRADA + "/");
    }

    /**
     * The path with its `.` and `..` segments resolved and its empty ones dropped, so
     * that no way of writing it hides `/auth`
     */
    private static String sinPuntos(String ruta) {
        Deque<String> partes = new ArrayDeque<>();
        for (String parte : (ruta == null ? "" : ruta).split("/")) {
            if ("..".equals(parte)) {
                partes.pollLast();
            } else if (!parte.isEmpty() && !".".equals(parte)) {
                partes.addLast(parte);
            }
        }
        return "/" + String.join("/", partes);
    }
}
