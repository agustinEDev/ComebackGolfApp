package com.comebackgolf.app;

import android.net.Uri;
import androidx.browser.customtabs.CustomTabsClient;
import androidx.browser.customtabs.CustomTabsIntent;
import com.getcapacitor.Plugin;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.util.Arrays;
import java.util.List;

/**
 * Opens Google's sign-in page in a Custom Tab: a browser tab on top of the app,
 * which closes by itself when the return comes back (web ADR-014).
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

    /** Tried in this order when the default browser does not show Custom Tabs */
    private static final List<String> NAVEGADORES = Arrays.asList(
        "com.android.chrome",
        "org.mozilla.firefox",
        "com.microsoft.emmx",
        "com.sec.android.app.sbrowser",
        "com.brave.browser"
    );

    /**
     * @return true when the page was opened in a Custom Tab; null to let Capacitor
     *     do what it does with any other address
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
        // A browser that can show Custom Tabs: the default one first and, if it
        // cannot, the first of the well-known ones that is installed. Addressed to it
        // by name: an Intent left open could be answered, on old Androids, by any app
        // that claims Google's address (RFC 8252, section 8.12)
        String navegador = CustomTabsClient.getPackageName(getContext(), NAVEGADORES);
        if (navegador == null) {
            return null;
        }
        CustomTabsIntent pestana = new CustomTabsIntent.Builder()
            // The address carries the state of the sign-in: not offered for sharing
            .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
            .build();
        pestana.intent.setPackage(navegador);
        try {
            pestana.launchUrl(getActivity(), url);
            return true;
        } catch (RuntimeException noSeAbrio) {
            // The browser went away or refused the Intent: Capacitor tries its way
            return null;
        }
    }
}
