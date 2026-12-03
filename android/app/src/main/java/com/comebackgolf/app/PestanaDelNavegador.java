package com.comebackgolf.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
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

    /**
     * Tells the page it is back, as when the person returns from the tab: the web's
     * buttons wait for it to work again (`useVueltaSinEntrar`). The script of the iOS
     * app (`AvisoALaPagina.deQueVolvio`)
     */
    static final String DE_QUE_VOLVIO = "window.dispatchEvent(new Event('focus'))";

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

    /**
     * No browser shows Custom Tabs: the default browser, as a plain page. Only the
     * default one (Android 11 and later): with none set, Android would show a chooser
     * that lists any app claiming the provider's address, so nothing opens instead.
     * Older Androids have no way to ask for that: a chooser, as Capacitor would show.
     *
     * @return true if something was opened
     */
    static boolean enElNavegador(Activity actividad, Uri url) {
        Intent navegador = new Intent(Intent.ACTION_VIEW, url).addCategory(Intent.CATEGORY_BROWSABLE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            navegador.addFlags(Intent.FLAG_ACTIVITY_REQUIRE_DEFAULT);
        }
        try {
            actividad.startActivity(navegador);
            return true;
        } catch (ActivityNotFoundException sinNavegador) {
            // No default browser, or none at all: nothing opens, and the WebView stays
            return false;
        }
    }
}
