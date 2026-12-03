package com.comebackgolf.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import androidx.browser.customtabs.CustomTabsIntent;
import com.getcapacitor.Plugin;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowPackageManager;
import org.robolectric.shadows.ShadowWebView;

/**
 * Where Google's sign-in page opens (web ADR-014). Google refuses to run inside the
 * WebView, and Capacitor would send it to the full browser:
 *
 *   G1  Google's sign-in (/o/oauth2/...)  | a Custom Tab of a named browser; a return is expected
 *   G2  any other site, or another page   | Capacitor decides, as before; no return expected
 *   G3  http, or a host that looks alike  | Capacitor decides, as before
 *   G4  no Custom Tabs, or it fails       | no crash; the default browser; the return is expected
 *   G5  the default browser has none      | the first installed of a short list of known browsers
 */
@RunWith(RobolectricTestRunner.class)
@Config(shadows = ShadowServiceWorkerController.class)
public class GoogleEnPestanaPluginTest {

    private static final String GOOGLE = "https://accounts.google.com/o/oauth2/v2/auth?client_id=x&state=login%3Aabc.app";

    private MainActivity actividad;
    private Plugin plugin;

    @Before
    public void arranca() {
        PackageInfo webView = new PackageInfo();
        webView.packageName = "com.google.android.webview";
        webView.versionName = "140.0.0.0";
        ShadowWebView.setCurrentWebViewPackage(webView);
        SalidaAGoogle.olvida(RuntimeEnvironment.getApplication());
        actividad = Robolectric.buildActivity(MainActivity.class).setup().get();
        plugin = actividad.getBridge().getPlugin("GoogleEnPestana").getInstance();
        // Whatever the start-up launched is not what these tests look at
        while (shadowOf(actividad).getNextStartedActivity() != null) {
            continue;
        }
    }

    /** A browser that shows Custom Tabs, and is the default one */
    private static void hayUnNavegadorConPestanas(String paquete) {
        ShadowPackageManager paquetes = shadowOf(RuntimeEnvironment.getApplication().getPackageManager());
        ResolveInfo navegador = new ResolveInfo();
        navegador.activityInfo = new ActivityInfo();
        navegador.activityInfo.packageName = paquete;
        navegador.activityInfo.name = paquete + ".Main";
        paquetes.addResolveInfoForIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("http://")), navegador);
        ResolveInfo servicio = new ResolveInfo();
        servicio.serviceInfo = new ServiceInfo();
        servicio.serviceInfo.packageName = paquete;
        servicio.serviceInfo.name = paquete + ".CustomTabs";
        paquetes.addResolveInfoForIntent(
            new Intent("android.support.customtabs.action.CustomTabsService").setPackage(paquete),
            servicio
        );
    }

    /** Whether the return of the sign-in of GOOGLE (its `state`) is expected. It spends the note. */
    private boolean seEsperaUnaVuelta() {
        return SalidaAGoogle.gasta(RuntimeEnvironment.getApplication(), "login:abc.app");
    }

    /** A browser that is installed but is not the default one */
    private static void estaInstalado(String paquete) {
        ShadowPackageManager paquetes = shadowOf(RuntimeEnvironment.getApplication().getPackageManager());
        ResolveInfo servicio = new ResolveInfo();
        servicio.serviceInfo = new ServiceInfo();
        servicio.serviceInfo.packageName = paquete;
        servicio.serviceInfo.name = paquete + ".CustomTabs";
        paquetes.addResolveInfoForIntent(
            new Intent("android.support.customtabs.action.CustomTabsService").setPackage(paquete),
            servicio
        );
    }

    @Test
    public void thePluginIsRegistered() {
        assertTrue(plugin instanceof GoogleEnPestanaPlugin);
    }

    @Test
    public void g1GoogleOpensInACustomTabOfThatBrowser() {
        hayUnNavegadorConPestanas("com.android.chrome");

        assertEquals(Boolean.TRUE, plugin.shouldOverrideLoad(Uri.parse(GOOGLE)));

        Intent abierto = shadowOf(actividad).getNextStartedActivity();
        assertEquals(Intent.ACTION_VIEW, abierto.getAction());
        assertEquals(GOOGLE, abierto.getDataString());
        // What makes it a Custom Tab and not the full browser
        assertTrue(abierto.hasExtra("android.support.customtabs.extra.SESSION"));
        // Sent to that browser by name: nobody else can answer
        assertEquals("com.android.chrome", abierto.getPackage());
        // The address of the sign-in is not offered for sharing
        assertEquals(
            CustomTabsIntent.SHARE_STATE_OFF,
            abierto.getIntExtra(CustomTabsIntent.EXTRA_SHARE_STATE, CustomTabsIntent.SHARE_STATE_DEFAULT)
        );
        assertNull(shadowOf(actividad).getNextStartedActivity());
        // And from now a return is expected
        assertTrue(seEsperaUnaVuelta());
    }

    @Test
    public void g1ThroughTheBridgeTheWebViewDoesNotLoadGoogle() {
        // The way the web app's `location.href = <Google>` arrives
        hayUnNavegadorConPestanas("org.mozilla.firefox");
        String antes = shadowOf(actividad.getBridge().getWebView()).getLastLoadedUrl();

        assertTrue(actividad.getBridge().launchIntent(Uri.parse(GOOGLE)));

        Intent abierto = shadowOf(actividad).getNextStartedActivity();
        assertTrue(abierto.hasExtra("android.support.customtabs.extra.SESSION"));
        assertEquals("org.mozilla.firefox", abierto.getPackage());
        assertEquals(antes, shadowOf(actividad.getBridge().getWebView()).getLastLoadedUrl());
    }

    @Test
    public void g1TheNoteKeepsTheStateOfThatSignIn() {
        hayUnNavegadorConPestanas("com.android.chrome");

        plugin.shouldOverrideLoad(Uri.parse(GOOGLE));

        // Another state is not its return; its own is
        assertFalse(SalidaAGoogle.gasta(RuntimeEnvironment.getApplication(), "login:otro.app"));
        assertTrue(seEsperaUnaVuelta());
    }

    @Test
    public void g5WhenTheDefaultBrowserHasNoCustomTabsAKnownOneIsUsed() {
        // The default browser cannot show Custom Tabs, but Chrome is installed
        ShadowPackageManager paquetes = shadowOf(RuntimeEnvironment.getApplication().getPackageManager());
        ResolveInfo porDefecto = new ResolveInfo();
        porDefecto.activityInfo = new ActivityInfo();
        porDefecto.activityInfo.packageName = "com.example.navegador";
        porDefecto.activityInfo.name = "com.example.navegador.Main";
        paquetes.addResolveInfoForIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("http://")), porDefecto);
        estaInstalado("com.android.chrome");

        assertEquals(Boolean.TRUE, plugin.shouldOverrideLoad(Uri.parse(GOOGLE)));

        Intent abierto = shadowOf(actividad).getNextStartedActivity();
        assertEquals("com.android.chrome", abierto.getPackage());
        assertTrue(abierto.hasExtra("android.support.customtabs.extra.SESSION"));
    }

    @Test
    public void g5TheDefaultBrowserKeepsPriorityAndTheListIsInOrder() {
        // The default one shows Custom Tabs: it is used, whatever else is installed
        hayUnNavegadorConPestanas("org.mozilla.firefox");
        estaInstalado("com.android.chrome");
        plugin.shouldOverrideLoad(Uri.parse(GOOGLE));
        assertEquals("org.mozilla.firefox", shadowOf(actividad).getNextStartedActivity().getPackage());
    }

    @Test
    public void g5AmongTheKnownOnesTheFirstInstalledIsUsed() {
        // No default browser with Custom Tabs: Chrome goes before Brave
        estaInstalado("com.brave.browser");
        estaInstalado("com.android.chrome");
        plugin.shouldOverrideLoad(Uri.parse(GOOGLE));
        assertEquals("com.android.chrome", shadowOf(actividad).getNextStartedActivity().getPackage());
    }

    @Test
    public void g5AnAppThatIsNotAKnownBrowserIsNeverUsed() {
        // It offers the Custom Tabs service, but it is neither the default browser
        // nor one of the list
        estaInstalado("com.atacante.falso");

        assertEquals(Boolean.TRUE, plugin.shouldOverrideLoad(Uri.parse(GOOGLE)));
        // Not a Custom Tab, and not addressed to it: the default browser's way
        Intent abierto = shadowOf(actividad).getNextStartedActivity();
        assertFalse(abierto.hasExtra("android.support.customtabs.extra.SESSION"));
        assertNull(abierto.getPackage());
    }

    @Test
    public void g2AnyOtherSiteIsLeftToCapacitor() {
        hayUnNavegadorConPestanas("com.android.chrome");
        for (String direccion : new String[] {
            "https://www.comebackgolf.com/start",
            "https://www.google.com/",
            "https://maps.google.com/?q=golf",
            "https://example.org/",
            "mailto:hola@comebackgolf.com",
            "tel:+34600000000",
            // Google's host, but not its sign-in
            "https://accounts.google.com/",
            "https://accounts.google.com/Logout",
            "https://accounts.google.com/o/oauth2",
            "https://accounts.google.com/x/o/oauth2/v2/auth",
            "https://accounts.google.com/%6F/oauth2/v2/auth",
            "https://accounts.google.com",
        }) {
            assertNull(direccion, plugin.shouldOverrideLoad(Uri.parse(direccion)));
        }
        assertNull(shadowOf(actividad).getNextStartedActivity());
        // None of them is a trip to the sign-in: no return is expected
        assertFalse(seEsperaUnaVuelta());
    }

    @Test
    public void g3HttpOrALookAlikeHostIsLeftToCapacitor() {
        hayUnNavegadorConPestanas("com.android.chrome");
        for (String direccion : new String[] {
            "http://accounts.google.com/o/oauth2/v2/auth",
            "HTTPS://accounts.google.com/o/oauth2/v2/auth",
            "https://accounts.google.com.atacante.net/o/oauth2/v2/auth",
            "https://xaccounts.google.com/o/oauth2/v2/auth",
            "https://accounts.google.com@atacante.net/o/oauth2/v2/auth",
            "https://atacante.net\\@accounts.google.com/o/oauth2/v2/auth",
            "https://usuario@accounts.google.com/o/oauth2/v2/auth",
            "https://accounts.google.com:8443/o/oauth2/v2/auth",
            "https://ACCOUNTS.GOOGLE.COM/o/oauth2/v2/auth",
            "intent://accounts.google.com/o/oauth2/v2/auth",
            "https:accounts.google.com/o/oauth2/v2/auth",
        }) {
            assertNull(direccion, plugin.shouldOverrideLoad(Uri.parse(direccion)));
        }
        assertNull(plugin.shouldOverrideLoad(null));
        assertNull(shadowOf(actividad).getNextStartedActivity());
        assertFalse(seEsperaUnaVuelta());
    }

    @Test
    public void g4WithNoBrowserForCustomTabsTheDefaultBrowserOpensIt() {
        // No browser that shows Custom Tabs: the default browser, and only it; its
        // return is expected all the same
        assertEquals(Boolean.TRUE, plugin.shouldOverrideLoad(Uri.parse(GOOGLE)));

        Intent abierto = shadowOf(actividad).getNextStartedActivity();
        assertEquals(Intent.ACTION_VIEW, abierto.getAction());
        assertEquals(GOOGLE, abierto.getDataString());
        assertTrue(abierto.hasCategory(Intent.CATEGORY_BROWSABLE));
        assertTrue((abierto.getFlags() & Intent.FLAG_ACTIVITY_REQUIRE_DEFAULT) != 0);
        assertFalse(abierto.hasExtra("android.support.customtabs.extra.SESSION"));
        assertNull(shadowOf(actividad).getNextStartedActivity());
        assertTrue(seEsperaUnaVuelta());
        assertNotEquals(
            PestanaDelNavegador.DE_QUE_VOLVIO,
            shadowOf(actividad.getBridge().getWebView()).getLastEvaluatedJavascript()
        );
    }

    @Test
    public void g4IfTheBrowserCannotBeOpenedThereIsNoCrash() {
        hayUnNavegadorConPestanas("com.android.chrome");
        Application aplicacion = RuntimeEnvironment.getApplication();
        // The browser was removed in the meantime: starting it throws
        shadowOf(aplicacion).checkActivities(true);

        assertEquals(Boolean.TRUE, plugin.shouldOverrideLoad(Uri.parse(GOOGLE)));

        assertFalse(actividad.isFinishing());
        // Nothing opened: no return is expected, and the page is told it is back
        assertFalse(seEsperaUnaVuelta());
        assertEquals(
            PestanaDelNavegador.DE_QUE_VOLVIO,
            shadowOf(actividad.getBridge().getWebView()).getLastEvaluatedJavascript()
        );
    }
}
