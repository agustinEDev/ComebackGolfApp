package com.comebackgolf.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.Intent;
import android.content.pm.PackageInfo;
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
import org.robolectric.shadows.ShadowWebView;

/**
 * Where Google's sign-in page opens (web ADR-014). Google refuses to run inside the
 * WebView, and Capacitor would send it to the full browser:
 *
 *   G1  https://accounts.google.com/...   | a Custom Tab, on top of the app
 *   G2  any other site                    | Capacitor decides, as before
 *   G3  http, or a host that looks alike  | Capacitor decides, as before
 *   G4  nothing can open it               | no crash; Capacitor decides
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
        actividad = Robolectric.buildActivity(MainActivity.class).setup().get();
        plugin = actividad.getBridge().getPlugin("GoogleEnPestana").getInstance();
        // Whatever the start-up launched is not what these tests look at
        while (shadowOf(actividad).getNextStartedActivity() != null) {
            continue;
        }
    }

    @Test
    public void thePluginIsRegistered() {
        assertTrue(plugin instanceof GoogleEnPestanaPlugin);
    }

    @Test
    public void g1GoogleOpensInACustomTab() {
        assertEquals(Boolean.TRUE, plugin.shouldOverrideLoad(Uri.parse(GOOGLE)));

        Intent abierto = shadowOf(actividad).getNextStartedActivity();
        assertEquals(Intent.ACTION_VIEW, abierto.getAction());
        assertEquals(GOOGLE, abierto.getDataString());
        // What makes it a Custom Tab and not the full browser
        assertTrue(abierto.hasExtra("android.support.customtabs.extra.SESSION"));
        // The address of the sign-in is not offered for sharing
        assertEquals(
            CustomTabsIntent.SHARE_STATE_OFF,
            abierto.getIntExtra(CustomTabsIntent.EXTRA_SHARE_STATE, CustomTabsIntent.SHARE_STATE_DEFAULT)
        );
        assertNull(shadowOf(actividad).getNextStartedActivity());
    }

    @Test
    public void g1ThroughTheBridgeTheWebViewDoesNotLoadGoogle() {
        // The way the web app's `location.href = <Google>` arrives
        assertTrue(actividad.getBridge().launchIntent(Uri.parse(GOOGLE)));

        Intent abierto = shadowOf(actividad).getNextStartedActivity();
        assertTrue(abierto.hasExtra("android.support.customtabs.extra.SESSION"));
    }

    @Test
    public void g2AnyOtherSiteIsLeftToCapacitor() {
        for (String direccion : new String[] {
            "https://www.comebackgolf.com/start",
            "https://www.google.com/",
            "https://maps.google.com/?q=golf",
            "https://example.org/",
            "mailto:hola@comebackgolf.com",
            "tel:+34600000000",
        }) {
            assertNull(direccion, plugin.shouldOverrideLoad(Uri.parse(direccion)));
        }
        assertNull(shadowOf(actividad).getNextStartedActivity());
    }

    @Test
    public void g3HttpOrALookAlikeHostIsLeftToCapacitor() {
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
        }) {
            assertNull(direccion, plugin.shouldOverrideLoad(Uri.parse(direccion)));
        }
        assertNull(plugin.shouldOverrideLoad(null));
        assertNull(shadowOf(actividad).getNextStartedActivity());
    }

    @Test
    public void g4WithNothingToOpenItThereIsNoCrash() {
        Application aplicacion = RuntimeEnvironment.getApplication();
        shadowOf(aplicacion).checkActivities(true);

        assertNull(plugin.shouldOverrideLoad(Uri.parse(GOOGLE)));
        // And Capacitor's own attempt does not crash either
        assertTrue(actividad.getBridge().launchIntent(Uri.parse(GOOGLE)));
        assertFalse(actividad.isFinishing());
    }
}
