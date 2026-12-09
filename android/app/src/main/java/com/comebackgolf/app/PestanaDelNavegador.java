package com.comebackgolf.app;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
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
     * No browser shows Custom Tabs: the default browser, as a plain page, addressed to
     * it by name. With no default browser (Android would show its chooser, which lists
     * any app that claims the provider's address), none at all, or one Android will not
     * start, nothing opens. The same on every Android version.
     *
     * @return true if the page was opened
     */
    static boolean enElNavegador(Activity actividad, Uri url) {
        String navegador = navegadorPorDefecto(actividad);
        if (navegador == null) {
            return false;
        }
        Intent pagina = new Intent(Intent.ACTION_VIEW, url).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(navegador);
        try {
            actividad.startActivity(pagina);
            return true;
        } catch (RuntimeException noSeAbrio) {
            // One the system will not let the app start, or that went away: nothing
            // opens, and the WebView stays
            return false;
        }
    }

    /**
     * The package of the default browser: what answers a page of any site by default.
     * Only browsers answer every https page; with none set as the default, Android
     * answers with its own chooser (package `android`), which is not one.
     *
     * @return null if there is no default browser
     */
    private static String navegadorPorDefecto(Activity actividad) {
        ResolveInfo porDefecto = actividad
            .getPackageManager()
            .resolveActivity(cualquierWeb(), PackageManager.MATCH_DEFAULT_ONLY);
        if (porDefecto == null || porDefecto.activityInfo == null) {
            return null;
        }
        String paquete = porDefecto.activityInfo.packageName;
        boolean esUnNavegador = paquete != null && !"android".equals(paquete) && !paquete.equals(actividad.getPackageName());
        return esUnNavegador ? paquete : null;
    }

    /** A page of any site, the question that finds the default browser */
    static Intent cualquierWeb() {
        return new Intent(Intent.ACTION_VIEW, Uri.parse("https://")).addCategory(Intent.CATEGORY_BROWSABLE);
    }
}
