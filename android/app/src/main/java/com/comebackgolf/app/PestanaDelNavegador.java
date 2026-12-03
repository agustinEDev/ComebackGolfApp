package com.comebackgolf.app;

import android.app.Activity;
import android.net.Uri;
import androidx.browser.customtabs.CustomTabsClient;
import androidx.browser.customtabs.CustomTabsIntent;
import java.util.Arrays;
import java.util.List;

/**
 * Opens a sign-in page (Google's, Apple's) in a Custom Tab: a browser tab on top of
 * the app, which closes by itself when the return comes back (web ADR-014).
 */
final class PestanaDelNavegador {

    /** Tried in this order when the default browser does not show Custom Tabs */
    private static final List<String> NAVEGADORES = Arrays.asList(
        "com.android.chrome",
        "org.mozilla.firefox",
        "com.microsoft.emmx",
        "com.sec.android.app.sbrowser",
        "com.brave.browser"
    );

    private PestanaDelNavegador() {}

    /**
     * @return true when the page was opened in a Custom Tab; false when no browser
     *     can show one, or the one found would not open
     */
    static boolean abre(Activity actividad, Uri url) {
        // A browser that can show Custom Tabs: the default one first and, if it
        // cannot, the first of the well-known ones that is installed. Addressed to it
        // by name: an Intent left open could be answered, on old Androids, by any app
        // that claims the provider's address (RFC 8252, section 8.12)
        String navegador = CustomTabsClient.getPackageName(actividad, NAVEGADORES);
        if (navegador == null) {
            return false;
        }
        CustomTabsIntent pestana = new CustomTabsIntent.Builder()
            // The address carries the state of the sign-in: not offered for sharing
            .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
            .build();
        pestana.intent.setPackage(navegador);
        try {
            pestana.launchUrl(actividad, url);
            return true;
        } catch (RuntimeException noSeAbrio) {
            // The browser went away or refused the Intent
            return false;
        }
    }
}
