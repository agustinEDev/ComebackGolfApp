package com.comebackgolf.app;

import android.content.ActivityNotFoundException;
import android.content.Intent;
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
 * Apple's sign-in never loads in the WebView, whatever the configuration says: an
 * embedded web view is no place for a provider's sign-in page (RFC 8252), where the
 * person cannot tell that it is Apple's. Every address of Apple's sign-in (`/auth` and anything under it on
 * `appleid.apple.com`, however the host is written) is taken here and never handed
 * back to Capacitor:
 *
 *   - its authorization, written as the web app writes it: a Custom Tab, or the
 *     system browser if no browser shows Custom Tabs;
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
     *     or refused); null for anything else, which Capacitor decides
     */
    @Override
    public Boolean shouldOverrideLoad(Uri url) {
        if (!esLaEntradaDeApple(url)) {
            return null;
        }
        if (esLaAutorizacion(url)) {
            // From here a return is expected, whoever ends up opening the page
            SalidaAApple.apunta(getContext(), url.getQueryParameter("state"));
            if (!PestanaDelNavegador.abre(getActivity(), url)) {
                enElNavegador(url);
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

    /**
     * No browser shows Custom Tabs: the system one, as Capacitor would open any other
     * site, but here so that it never falls back to the WebView.
     */
    private void enElNavegador(Uri url) {
        Intent navegador = new Intent(Intent.ACTION_VIEW, url).addCategory(Intent.CATEGORY_BROWSABLE);
        try {
            getActivity().startActivity(navegador);
        } catch (ActivityNotFoundException sinNavegador) {
            // No browser at all: nothing opens, and the WebView stays where it is
        }
    }
}
