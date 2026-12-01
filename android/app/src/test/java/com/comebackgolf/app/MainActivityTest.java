package com.comebackgolf.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.WebView;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowWebView;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = ShadowServiceWorkerController.class)
public class MainActivityTest {

    /** Robolectric has no WebView installed: Capacitor checks its version at start-up */
    @Before
    public void unWebViewModerno() {
        PackageInfo webView = new PackageInfo();
        webView.packageName = "com.google.android.webview";
        webView.versionName = "140.0.0.0";
        ShadowWebView.setCurrentWebViewPackage(webView);
    }

    private static ActivityController<MainActivity> arranca() {
        return Robolectric.buildActivity(MainActivity.class).setup();
    }

    @Test
    public void theBlockingPluginsReplaceTheCoreOnes() {
        MainActivity actividad = arranca().get();
        assertTrue(actividad.getBridge().getPlugin("CapacitorHttp").getInstance() instanceof BlockedHttpPlugin);
        assertTrue(actividad.getBridge().getPlugin("CapacitorCookies").getInstance() instanceof BlockedCookiesPlugin);
        assertTrue(actividad.getBridge().getPlugin("WebView").getInstance() instanceof BlockedWebViewPlugin);
    }

    @Test
    public void theCoreJavaScriptInterfacesAreRemoved() {
        WebView webView = arranca().get().getBridge().getWebView();
        assertNull(shadowOf(webView).getJavascriptInterface("CapacitorCookiesAndroidInterface"));
        assertNull(shadowOf(webView).getJavascriptInterface("CapacitorHttpAndroidInterface"));
    }

    @Test
    public void backLeavesTheAppFromTheErrorPage() {
        // Going back would retry the load that failed and show the error page again
        MainActivity actividad = arranca().get();
        WebView webView = actividad.getBridge().getWebView();
        webView.loadUrl(actividad.getBridge().getErrorUrl());
        shadowOf(webView).setCanGoBack(true);
        int antes = shadowOf(webView).getGoBackInvocations();

        actividad.getOnBackPressedDispatcher().onBackPressed();

        assertEquals(antes, shadowOf(webView).getGoBackInvocations());
        assertTrue(actividad.isFinishing());
    }

    @Test
    public void backGoesBackInTheWebAppWhenItCan() {
        MainActivity actividad = arranca().get();
        ShadowWebView webView = shadowOf(actividad.getBridge().getWebView());
        webView.setCanGoBack(true);
        int antes = webView.getGoBackInvocations();

        actividad.getOnBackPressedDispatcher().onBackPressed();

        assertEquals(antes + 1, webView.getGoBackInvocations());
        assertFalse(actividad.isFinishing());
    }

    @Test
    public void backLeavesTheAppOnItsFirstScreen() {
        MainActivity actividad = arranca().get();
        shadowOf(actividad.getBridge().getWebView()).setCanGoBack(false);

        actividad.getOnBackPressedDispatcher().onBackPressed();

        assertTrue(actividad.isFinishing());
    }

    @Test
    public void leavingTheForegroundDoesNotFail() {
        // onPause flushes the cookies off the main thread
        arranca().pause().stop();
    }

    // The return from Google's sign-in (web ADR-014). What makes an address a
    // return is VueltaDeGoogleTest's; here, what the activity does with it

    private static final String VUELTA = "https://www.comebackgolf.com/auth/google/app-callback?code=abc&state=login%3Aabc.app";

    private static Intent ver(String direccion) {
        return new Intent(Intent.ACTION_VIEW, Uri.parse(direccion));
    }

    private static String cargada(MainActivity actividad) {
        return shadowOf(actividad.getBridge().getWebView()).getLastLoadedUrl();
    }

    @Test
    public void n1AReturnFromGoogleIsLoadedInTheWebView() {
        ActivityController<MainActivity> controlador = arranca();
        MainActivity actividad = controlador.get();

        controlador.newIntent(ver(VUELTA));

        assertEquals(VUELTA, cargada(actividad));
    }

    @Test
    public void n2AnythingElseDoesNotMoveTheWebView() {
        ActivityController<MainActivity> controlador = arranca();
        MainActivity actividad = controlador.get();
        String antes = cargada(actividad);

        for (Intent otro : new Intent[] {
            ver("https://www.comebackgolf.com/auth/google/callback?code=abc&state=x"),
            ver("https://www.comebackgolf.com/profile/edit"),
            ver("https://atacante.net/auth/google/app-callback?code=abc"),
            ver("javascript:alert(1)"),
            ver("file:///data/data/com.comebackgolf.app/shared_prefs/x.xml"),
            new Intent(Intent.ACTION_MAIN),
            new Intent(Intent.ACTION_SEND, Uri.parse(VUELTA)),
        }) {
            controlador.newIntent(otro);
            assertEquals(String.valueOf(otro), antes, cargada(actividad));
        }
    }

    @Test
    public void n6TheLauncherIntentLoadsTheStartScreen() {
        MainActivity actividad = arranca().get();

        assertEquals("https://www.comebackgolf.com/start", cargada(actividad));
    }

    @Test
    public void n7StartedByTheReturnTheAppLoadsIt() {
        // The app was not running: Android starts it with the return
        MainActivity actividad = Robolectric.buildActivity(MainActivity.class, ver(VUELTA)).setup().get();

        assertEquals(VUELTA, cargada(actividad));
    }

    @Test
    public void n8RecreatedWithTheSameReturnItDoesNotLoadItAgain() {
        // Android killed the app and recreates the activity with the Intent it was
        // first started with: that code is spent, loading it would only show an error
        MainActivity actividad = Robolectric
            .buildActivity(MainActivity.class, ver(VUELTA))
            .create(new Bundle())
            .start()
            .resume()
            .get();

        assertEquals("https://www.comebackgolf.com/start", cargada(actividad));
    }

    @Test
    public void n8RecreatedItStillTakesANewReturn() {
        ActivityController<MainActivity> controlador = Robolectric
            .buildActivity(MainActivity.class, ver(VUELTA))
            .create(new Bundle())
            .start()
            .resume();

        controlador.newIntent(ver(VUELTA + "2"));

        assertEquals(VUELTA + "2", cargada(controlador.get()));
    }

    @Test
    public void theGooglePluginDoesNotReplaceACoreOne() {
        MainActivity actividad = arranca().get();
        assertTrue(actividad.getBridge().getPlugin("GoogleEnPestana").getInstance() instanceof GoogleEnPestanaPlugin);
        // And the blocking ones are still the ones answering
        assertTrue(actividad.getBridge().getPlugin("WebView").getInstance() instanceof BlockedWebViewPlugin);
    }
}
