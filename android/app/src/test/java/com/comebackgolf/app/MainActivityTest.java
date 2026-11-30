package com.comebackgolf.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.pm.PackageInfo;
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
    }

    @Test
    public void theCookiesJavaScriptInterfaceIsRemoved() {
        WebView webView = arranca().get().getBridge().getWebView();
        assertNull(shadowOf(webView).getJavascriptInterface("CapacitorCookiesAndroidInterface"));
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
}
