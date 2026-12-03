package com.comebackgolf.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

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
 * Where Apple's sign-in page opens (web ADR-016). Never in the WebView:
 *
 *   P1  Apple's authorization, as the web writes it | a Custom Tab of a named browser; a return is expected
 *   P2  no browser shows Custom Tabs, or it fails   | the system browser, never the WebView; the return is expected
 *   P3  any other way of writing Apple's sign-in    | refused: nothing opens, no return expected
 *   P4  Apple's other pages, any other site         | Capacitor decides, as before
 */
@RunWith(RobolectricTestRunner.class)
@Config(shadows = ShadowServiceWorkerController.class)
public class AppleEnPestanaPluginTest {

    private static final String ESTADO = "login:0123456789abcdef0123456789abcdef.app";
    private static final String APPLE =
        "https://appleid.apple.com/auth/authorize?client_id=com.comebackgolf.web&redirect_uri=" +
        "https%3A%2F%2Fapi.comebackgolf.com%2Fapi%2Fv1%2Fauth%2Fapple%2Fapp-callback&response_type=code&" +
        "response_mode=form_post&scope=name%20email&state=login%3A0123456789abcdef0123456789abcdef.app&nonce=ab";

    private MainActivity actividad;
    private Plugin plugin;

    @Before
    public void arranca() {
        PackageInfo webView = new PackageInfo();
        webView.packageName = "com.google.android.webview";
        webView.versionName = "140.0.0.0";
        ShadowWebView.setCurrentWebViewPackage(webView);
        SalidaAApple.olvida(RuntimeEnvironment.getApplication());
        SalidaAGoogle.olvida(RuntimeEnvironment.getApplication());
        actividad = Robolectric.buildActivity(MainActivity.class).setup().get();
        plugin = actividad.getBridge().getPlugin("AppleEnPestana").getInstance();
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

    /** Whether the return of the sign-in of APPLE is expected. It spends the note. */
    private static boolean seEsperaUnaVuelta() {
        return SalidaAApple.dejaPasar(RuntimeEnvironment.getApplication(), ESTADO);
    }

    private String ultimoScript() {
        return shadowOf(actividad.getBridge().getWebView()).getLastEvaluatedJavascript();
    }

    private String cargada() {
        return shadowOf(actividad.getBridge().getWebView()).getLastLoadedUrl();
    }

    @Test
    public void thePluginIsRegistered() {
        assertTrue(plugin instanceof AppleEnPestanaPlugin);
    }

    @Test
    public void p1AppleOpensInACustomTabOfThatBrowser() {
        hayUnNavegadorConPestanas("com.android.chrome");

        assertEquals(Boolean.TRUE, plugin.shouldOverrideLoad(Uri.parse(APPLE)));

        Intent abierto = shadowOf(actividad).getNextStartedActivity();
        assertEquals(Intent.ACTION_VIEW, abierto.getAction());
        assertEquals(APPLE, abierto.getDataString());
        assertTrue(abierto.hasExtra("android.support.customtabs.extra.SESSION"));
        assertEquals("com.android.chrome", abierto.getPackage());
        assertEquals(
            CustomTabsIntent.SHARE_STATE_OFF,
            abierto.getIntExtra(CustomTabsIntent.EXTRA_SHARE_STATE, CustomTabsIntent.SHARE_STATE_DEFAULT)
        );
        assertNull(shadowOf(actividad).getNextStartedActivity());
        assertTrue(seEsperaUnaVuelta());
        assertNotEquals(PestanaDelNavegador.DE_QUE_VOLVIO, ultimoScript());
    }

    @Test
    public void p1ThroughTheBridgeTheWebViewDoesNotLoadApple() {
        // The way the web app's `location.href = <Apple>` arrives
        hayUnNavegadorConPestanas("org.mozilla.firefox");
        String antes = cargada();

        assertTrue(actividad.getBridge().launchIntent(Uri.parse(APPLE)));

        Intent abierto = shadowOf(actividad).getNextStartedActivity();
        assertTrue(abierto.hasExtra("android.support.customtabs.extra.SESSION"));
        assertEquals("org.mozilla.firefox", abierto.getPackage());
        assertEquals(antes, cargada());
    }

    @Test
    public void p1OnlyAppleNotesItsTrip() {
        // Apple's trip is Apple's: Google's wait is not touched
        hayUnNavegadorConPestanas("com.android.chrome");
        plugin.shouldOverrideLoad(Uri.parse(APPLE));

        assertFalse(SalidaAGoogle.gasta(RuntimeEnvironment.getApplication(), ESTADO));
        assertFalse(SalidaAApple.dejaPasar(RuntimeEnvironment.getApplication(), "login:otro.app"));
        assertTrue(seEsperaUnaVuelta());
    }

    @Test
    public void p2WithNoBrowserForCustomTabsTheDefaultBrowserOpensItByName() {
        // A default browser that shows no Custom Tabs
        NavegadorPorDefecto.es("com.example.navegador");
        String antes = cargada();

        assertEquals(Boolean.TRUE, plugin.shouldOverrideLoad(Uri.parse(APPLE)));

        Intent abierto = shadowOf(actividad).getNextStartedActivity();
        assertEquals(Intent.ACTION_VIEW, abierto.getAction());
        assertEquals(APPLE, abierto.getDataString());
        assertTrue(abierto.hasCategory(Intent.CATEGORY_BROWSABLE));
        // Addressed to the default browser: no chooser, nobody else can answer
        assertEquals("com.example.navegador", abierto.getPackage());
        assertFalse(abierto.hasExtra("android.support.customtabs.extra.SESSION"));
        assertEquals(antes, cargada());
        assertTrue(seEsperaUnaVuelta());
        assertNotEquals(PestanaDelNavegador.DE_QUE_VOLVIO, ultimoScript());
    }

    @Test
    public void p2WithNoDefaultBrowserNothingOpensAndThePageIsTold() {
        // No browser shows Custom Tabs, and none is the default: Android would show
        // its chooser (the "android" resolver), which is never used
        NavegadorPorDefecto.es("android", "com.android.internal.app.ResolverActivity");
        String antes = cargada();

        assertEquals(Boolean.TRUE, plugin.shouldOverrideLoad(Uri.parse(APPLE)));

        assertNull(shadowOf(actividad).getNextStartedActivity());
        assertEquals(antes, cargada());
        assertFalse(seEsperaUnaVuelta());
        assertEquals(PestanaDelNavegador.DE_QUE_VOLVIO, ultimoScript());
    }

    @Test
    public void p2WithNoBrowserAtAllNothingOpensAndThereIsNoCrash() {
        shadowOf(RuntimeEnvironment.getApplication()).checkActivities(true);
        String antes = cargada();

        assertEquals(Boolean.TRUE, plugin.shouldOverrideLoad(Uri.parse(APPLE)));

        assertFalse(actividad.isFinishing());
        assertEquals(antes, cargada());
        // Nothing opened: no return is expected, and the page is told it is back
        assertFalse(seEsperaUnaVuelta());
        assertEquals(PestanaDelNavegador.DE_QUE_VOLVIO, ultimoScript());
    }

    @Test
    public void p2IfTheCustomTabCannotBeOpenedTheWebViewStaysPut() {
        hayUnNavegadorConPestanas("com.android.chrome");
        // The browser was removed in the meantime: starting it throws, and so does the fallback
        shadowOf(RuntimeEnvironment.getApplication()).checkActivities(true);
        String antes = cargada();

        assertTrue(actividad.getBridge().launchIntent(Uri.parse(APPLE)));

        assertEquals(antes, cargada());
        assertFalse(seEsperaUnaVuelta());
        assertEquals(PestanaDelNavegador.DE_QUE_VOLVIO, ultimoScript());
    }

    @Test
    public void p3AnyOtherWayOfWritingAppleSignInIsRefused() {
        hayUnNavegadorConPestanas("com.android.chrome");
        String antes = cargada();
        for (String direccion : new String[] {
            "http://appleid.apple.com/auth/authorize?state=x",
            "HTTPS://appleid.apple.com/auth/authorize",
            "https://APPLEID.apple.com/auth/authorize",
            "https://appleid.apple.com./auth/authorize",
            "https://appleid.apple.com../auth/authorize",
            "https://appleid.apple.com:443/auth/authorize",
            "https://usuario@appleid.apple.com/auth/authorize",
            "https://appleid.apple.com/auth",
            "https://appleid.apple.com/auth/",
            "https://appleid.apple.com/auth/authorize/",
            "https://appleid.apple.com/auth/authorize/continue",
            "https://appleid.apple.com/auth/revoke",
            "https://appleid.apple.com//auth/authorize",
            "https://appleid.apple.com/./auth/authorize",
            "https://appleid.apple.com/account/../auth/authorize",
            "https://appleid.apple.com/%61uth/authorize",
            "intent://appleid.apple.com/auth/authorize",
        }) {
            assertEquals(direccion, Boolean.TRUE, plugin.shouldOverrideLoad(Uri.parse(direccion)));
            assertTrue(direccion, actividad.getBridge().launchIntent(Uri.parse(direccion)));
        }
        assertNull(shadowOf(actividad).getNextStartedActivity());
        assertEquals(antes, cargada());
        assertFalse(SalidaAApple.dejaPasar(RuntimeEnvironment.getApplication(), "x"));
    }

    @Test
    public void p4EverythingElseIsLeftToCapacitor() {
        hayUnNavegadorConPestanas("com.android.chrome");
        for (String direccion : new String[] {
            "https://appleid.apple.com/",
            "https://appleid.apple.com",
            "https://appleid.apple.com/account/manage",
            "https://appleid.apple.com/authorize",
            "https://appleid.apple.com/authx/authorize",
            "https://appleid.apple.com/auth/../account",
            "https://appleid.apple.com/AUTH/authorize",
            "https://appleid.apple.com/?r=/auth/authorize",
            "https://appleid.apple.com.atacante.net/auth/authorize",
            "https://xappleid.apple.com/auth/authorize",
            "https://apple.com/auth/authorize",
            "https://idmsa.apple.com/auth/authorize",
            "https://www.comebackgolf.com/auth/apple/callback",
            "https://www.comebackgolf.com/?r=https://appleid.apple.com/auth/authorize",
            "https://accounts.google.com/",
            "mailto:hola@comebackgolf.com",
            "https:appleid.apple.com/auth/authorize",
        }) {
            assertNull(direccion, plugin.shouldOverrideLoad(Uri.parse(direccion)));
        }
        assertNull(plugin.shouldOverrideLoad(null));
        assertNull(shadowOf(actividad).getNextStartedActivity());
        assertFalse(SalidaAApple.dejaPasar(RuntimeEnvironment.getApplication(), null));
    }

    @Test
    public void googleIsStillGooglesAndAppleIsNotTakenByIt() {
        // The two plugins answer for their own pages only
        hayUnNavegadorConPestanas("com.android.chrome");
        Plugin google = actividad.getBridge().getPlugin("GoogleEnPestana").getInstance();

        assertNull(google.shouldOverrideLoad(Uri.parse(APPLE)));
        assertNull(plugin.shouldOverrideLoad(Uri.parse("https://accounts.google.com/o/oauth2/v2/auth?state=x")));
    }

    @Test
    public void thePageIsToldTheSameWayAsOnIos() {
        // AvisoALaPagina.deQueVolvio of the Swift rules; the web's useVueltaSinEntrar listens to it
        assertEquals("window.dispatchEvent(new Event('focus'))", PestanaDelNavegador.DE_QUE_VOLVIO);
    }
}
