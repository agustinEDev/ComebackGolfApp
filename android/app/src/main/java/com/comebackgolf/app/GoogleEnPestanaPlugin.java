package com.comebackgolf.app;

import android.net.Uri;
import com.getcapacitor.Plugin;
import com.getcapacitor.annotation.CapacitorPlugin;

/**
 * Opens Google's sign-in page in a Custom Tab (PestanaDelNavegador), which closes by
 * itself when the return comes back (web ADR-014).
 *
 * Google refuses to run inside a WebView, and Capacitor sends any other site to the
 * full browser, which leaves the user outside the app. This only decides how that
 * one page opens. It has no methods of its own: JavaScript reaches nothing here but
 * what every Capacitor plugin inherits (listeners and permissions, of which it has
 * none). The web app keeps doing `location.href = <Google>`.
 */
@CapacitorPlugin(name = "GoogleEnPestana")
public class GoogleEnPestanaPlugin extends Plugin {

    private static final String GOOGLE = "accounts.google.com";
    private static final String OAUTH = "/o/oauth2/";

    /**
     * @return true for Google's sign-in (a Custom Tab, or the default browser); null
     *     to let Capacitor do what it does with any other address
     */
    @Override
    public Boolean shouldOverrideLoad(Uri url) {
        // The whole authority (no userinfo, no port, no look-alike) and only the
        // sign-in: the rest of that host is any other site
        if (
            url == null ||
            !"https".equals(url.getScheme()) ||
            !GOOGLE.equals(url.getEncodedAuthority()) ||
            !String.valueOf(url.getEncodedPath()).startsWith(OAUTH)
        ) {
            return null;
        }
        // From here a return is expected, whoever ends up opening the page
        SalidaAGoogle.apunta(getContext(), url.getQueryParameter("state"));
        // With no browser that shows Custom Tabs, or one that would not open: the
        // default browser, as Apple's (not Capacitor's way, which may show a chooser)
        if (!PestanaDelNavegador.abre(getActivity(), url) && !PestanaDelNavegador.enElNavegador(getActivity(), url)) {
            // Nothing opened: no return is coming, and the page gets its button back
            SalidaAGoogle.olvida(getContext());
            getBridge().getWebView().evaluateJavascript(PestanaDelNavegador.DE_QUE_VOLVIO, null);
        }
        return true;
    }
}
