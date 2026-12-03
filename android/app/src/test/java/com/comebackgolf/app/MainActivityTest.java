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
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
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
        // No trip to Google in flight, whatever the previous test left; and a clock
        // the tests can move
        ahora[0] = 1_800_000_000_000L;
        NotaDeSalida.reloj = () -> ahora[0];
        SalidaAGoogle.olvida(RuntimeEnvironment.getApplication());
        SalidaAApple.olvida(RuntimeEnvironment.getApplication());
    }

    private final long[] ahora = new long[1];

    @After
    public void elRelojDeVerdad() {
        NotaDeSalida.reloj = System::currentTimeMillis;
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

    /** The app has just sent the user to Google with the state of VUELTA: its return is expected */
    private static void salioAGoogle() {
        salioAGoogle("login:abc.app");
    }

    private static void salioAGoogle(String estado) {
        SalidaAGoogle.apunta(RuntimeEnvironment.getApplication(), estado);
    }

    @Test
    public void n1AReturnFromGoogleIsLoadedInTheWebView() {
        ActivityController<MainActivity> controlador = arranca();
        MainActivity actividad = controlador.get();
        salioAGoogle();

        controlador.newIntent(ver(VUELTA));

        assertEquals(VUELTA, cargada(actividad));
    }

    @Test
    public void n1TheSameReturnIsNotLoadedTwice() {
        ActivityController<MainActivity> controlador = arranca();
        MainActivity actividad = controlador.get();
        salioAGoogle();
        controlador.newIntent(ver(VUELTA));
        actividad.getBridge().getWebView().loadUrl("https://www.comebackgolf.com/dashboard");

        controlador.newIntent(ver(VUELTA));

        assertEquals("https://www.comebackgolf.com/dashboard", cargada(actividad));
    }

    @Test
    public void n10AReturnNobodyIsWaitingForDoesNotMoveTheWebView() {
        // Any app and any link can send it: without a sign-in started by the app it
        // would only throw away the screen the user is on
        ActivityController<MainActivity> controlador = arranca();
        MainActivity actividad = controlador.get();
        String antes = cargada(actividad);

        controlador.newIntent(ver(VUELTA));

        assertEquals(antes, cargada(actividad));
    }

    @Test
    public void n10AReturnThatComesTooLateDoesNotMoveTheWebView() {
        ActivityController<MainActivity> controlador = arranca();
        MainActivity actividad = controlador.get();
        String antes = cargada(actividad);
        salioAGoogle();
        ahora[0] += NotaDeSalida.VIDA_MS + 1;

        controlador.newIntent(ver(VUELTA));

        assertEquals(antes, cargada(actividad));
    }

    @Test
    public void n2AnythingElseDoesNotMoveTheWebViewNorSpendTheWait() {
        ActivityController<MainActivity> controlador = arranca();
        MainActivity actividad = controlador.get();
        String antes = cargada(actividad);
        salioAGoogle();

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
        // And the real return still gets in: none of those spent the wait
        controlador.newIntent(ver(VUELTA));
        assertEquals(VUELTA, cargada(actividad));
    }

    @Test
    public void n11TheReturnOfAnotherSignInDoesNotSpendTheWaitOfThisOne() {
        // A late return from an earlier attempt, or a link sent while the user is at
        // Google: it is not loaded, and the return of this sign-in still gets in
        ActivityController<MainActivity> controlador = arranca();
        MainActivity actividad = controlador.get();
        String antes = cargada(actividad);
        salioAGoogle();

        for (String ajena : new String[] {
            "https://www.comebackgolf.com/auth/google/app-callback?code=viejo&state=login%3Aviejo.app",
            "https://www.comebackgolf.com/auth/google/app-callback?code=x",
            "https://www.comebackgolf.com/auth/google/app-callback",
            "https://www.comebackgolf.com/auth/google/app-callback?state=&code=x",
        }) {
            controlador.newIntent(ver(ajena));
            assertEquals(ajena, antes, cargada(actividad));
        }

        controlador.newIntent(ver(VUELTA));
        assertEquals(VUELTA, cargada(actividad));
    }

    @Test
    public void n11ACancelledSignInComesBackWithItsStateToo() {
        ActivityController<MainActivity> controlador = arranca();
        salioAGoogle();
        String cancelada = "https://www.comebackgolf.com/auth/google/app-callback?error=access_denied&state=login%3Aabc.app";

        controlador.newIntent(ver(cancelada));

        assertEquals(cancelada, cargada(controlador.get()));
    }

    @Test
    public void n6TheLauncherIntentLoadsTheStartScreen() {
        MainActivity actividad = arranca().get();

        assertEquals("https://www.comebackgolf.com/start", cargada(actividad));
    }

    @Test
    public void n7StartedByTheReturnTheAppLoadsIt() {
        // Android killed the app while the user was at Google, and starts it again
        // with the return: the note of the trip is still there
        salioAGoogle();

        MainActivity actividad = Robolectric.buildActivity(MainActivity.class, ver(VUELTA)).setup().get();

        assertEquals(VUELTA, cargada(actividad));
    }

    @Test
    public void n7StartedByTheReturnWithSavedStateItLoadsItToo() {
        // The same, when Android kept the state of the activity it killed
        salioAGoogle();

        MainActivity actividad = Robolectric
            .buildActivity(MainActivity.class, ver(VUELTA))
            .create(new Bundle())
            .start()
            .resume()
            .get();

        assertEquals(VUELTA, cargada(actividad));
    }

    @Test
    public void n8StartedAgainWithASpentReturnItShowsTheStartScreen() {
        // The task was created by the return; later Android starts the activity again
        // with that same Intent. The return was used: nobody is waiting for it
        salioAGoogle();
        Robolectric.buildActivity(MainActivity.class, ver(VUELTA)).setup();

        MainActivity actividad = Robolectric.buildActivity(MainActivity.class, ver(VUELTA)).setup().get();

        assertEquals("https://www.comebackgolf.com/start", cargada(actividad));
    }

    @Test
    public void n8AReturnReplayedFromTheRecentAppsIsIgnored() {
        // Reopened from the recent apps, Android hands the old Intent over again,
        // flagged. Even with a new trip in flight, that one is not its return
        ActivityController<MainActivity> controlador = arranca();
        MainActivity actividad = controlador.get();
        String antes = cargada(actividad);
        salioAGoogle();

        controlador.newIntent(ver(VUELTA).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY));

        assertEquals(antes, cargada(actividad));
        // And it did not spend the wait of the trip in flight
        controlador.newIntent(ver(VUELTA));
        assertEquals(VUELTA, cargada(actividad));
    }

    @Test
    public void theExtrasOfTheStartingIntentAreDropped() {
        // Capacitor would read its own settings from them
        Intent conExtras = new Intent(Intent.ACTION_MAIN).putExtra("KeepRunning", false).putExtra("otra", "cosa");

        MainActivity actividad = Robolectric.buildActivity(MainActivity.class, conExtras).setup().get();

        assertNull(actividad.getIntent().getExtras());
        assertTrue(actividad.getBridge().shouldKeepRunning());
    }

    @Test
    public void theGooglePluginDoesNotReplaceACoreOne() {
        MainActivity actividad = arranca().get();
        assertTrue(actividad.getBridge().getPlugin("GoogleEnPestana").getInstance() instanceof GoogleEnPestanaPlugin);
        // And the blocking ones are still the ones answering
        assertTrue(actividad.getBridge().getPlugin("WebView").getInstance() instanceof BlockedWebViewPlugin);
    }

    // The return from Apple's sign-in (web ADR-016). What makes an address a return is
    // VueltaDeAppleTest's; here, what the activity does with it

    private static final String ESTADO_DE_APPLE = "login:0123456789abcdef0123456789abcdef.app";
    private static final String VUELTA_DE_APPLE =
        "https://www.comebackgolf.com/auth/apple/app-callback?ticket=a1b2c3d4.AbC-d_e&state=login%3A0123456789abcdef0123456789abcdef.app";

    private static void salioAApple() {
        SalidaAApple.apunta(RuntimeEnvironment.getApplication(), ESTADO_DE_APPLE);
    }

    @Test
    public void a1AReturnFromAppleIsLoadedInTheWebViewOnce() {
        ActivityController<MainActivity> controlador = arranca();
        MainActivity actividad = controlador.get();
        salioAApple();

        controlador.newIntent(ver(VUELTA_DE_APPLE));
        assertEquals(VUELTA_DE_APPLE, cargada(actividad));

        actividad.getBridge().getWebView().loadUrl("https://www.comebackgolf.com/dashboard");
        controlador.newIntent(ver(VUELTA_DE_APPLE));
        assertEquals("https://www.comebackgolf.com/dashboard", cargada(actividad));
    }

    @Test
    public void a1ACancelledAppleSignInComesBackToo() {
        ActivityController<MainActivity> controlador = arranca();
        salioAApple();
        String cancelada =
            "https://www.comebackgolf.com/auth/apple/app-callback?error=user_cancelled_authorize&state=login%3A0123456789abcdef0123456789abcdef.app";

        controlador.newIntent(ver(cancelada));

        assertEquals(cancelada, cargada(controlador.get()));
    }

    @Test
    public void a1WhatLoadsIsTheReturnRebuiltNotTheIntent() {
        ActivityController<MainActivity> controlador = arranca();
        salioAApple();

        controlador.newIntent(
            ver(
                "https://www.comebackgolf.com/auth/apple/app-callback?state=login:0123456789abcdef0123456789abcdef.app&ticket=a1b2c3d4.AbC-d_e#x"
            )
        );

        assertEquals(VUELTA_DE_APPLE, cargada(controlador.get()));
    }

    @Test
    public void a2AnErrorWithNoStateIsLoadedWhileAppleIsAwaitedWithoutSpendingTheWait() {
        // The API could not check the state (it answers `?error=generic` alone): the
        // page shows its error instead of the app staying silent
        ActivityController<MainActivity> controlador = arranca();
        MainActivity actividad = controlador.get();
        String sinEstado = "https://www.comebackgolf.com/auth/apple/app-callback?error=generic";
        salioAApple();

        controlador.newIntent(ver(sinEstado));
        assertEquals(sinEstado, cargada(actividad));

        // Any app can send it: it does not spend the wait, so the real return still gets in
        controlador.newIntent(ver(VUELTA_DE_APPLE));
        assertEquals(VUELTA_DE_APPLE, cargada(actividad));
        // And now that the wait is spent, it does not get in any more
        actividad.getBridge().getWebView().loadUrl("https://www.comebackgolf.com/dashboard");
        controlador.newIntent(ver(sinEstado));
        assertEquals("https://www.comebackgolf.com/dashboard", cargada(actividad));
    }

    @Test
    public void a2AnErrorWithNoStateIsIgnoredWhenAppleIsNotAwaited() {
        ActivityController<MainActivity> controlador = arranca();
        MainActivity actividad = controlador.get();
        String antes = cargada(actividad);
        String sinEstado = "https://www.comebackgolf.com/auth/apple/app-callback?error=generic";

        controlador.newIntent(ver(sinEstado));
        assertEquals(antes, cargada(actividad));
        // Nor while Google, not Apple, is awaited
        salioAGoogle(ESTADO_DE_APPLE);
        controlador.newIntent(ver(sinEstado));
        assertEquals(antes, cargada(actividad));
    }

    @Test
    public void a8AnAppleReturnNobodyIsWaitingForDoesNotMoveTheWebView() {
        ActivityController<MainActivity> controlador = arranca();
        MainActivity actividad = controlador.get();
        String antes = cargada(actividad);

        // No trip at all; a trip to Google, not to Apple; a trip that is too old
        controlador.newIntent(ver(VUELTA_DE_APPLE));
        assertEquals(antes, cargada(actividad));
        salioAGoogle(ESTADO_DE_APPLE);
        controlador.newIntent(ver(VUELTA_DE_APPLE));
        assertEquals(antes, cargada(actividad));
        salioAApple();
        ahora[0] += NotaDeSalida.VIDA_MS + 1;
        controlador.newIntent(ver(VUELTA_DE_APPLE));
        assertEquals(antes, cargada(actividad));
    }

    @Test
    public void a8AGoogleReturnDoesNotSpendTheWaitForApple() {
        ActivityController<MainActivity> controlador = arranca();
        MainActivity actividad = controlador.get();
        String antes = cargada(actividad);
        salioAApple();

        controlador.newIntent(
            ver("https://www.comebackgolf.com/auth/google/app-callback?code=a&state=login%3A0123456789abcdef0123456789abcdef.app")
        );
        assertEquals(antes, cargada(actividad));

        controlador.newIntent(ver(VUELTA_DE_APPLE));
        assertEquals(VUELTA_DE_APPLE, cargada(actividad));
    }

    @Test
    public void a8AnythingElseDoesNotMoveTheWebViewNorSpendTheWait() {
        ActivityController<MainActivity> controlador = arranca();
        MainActivity actividad = controlador.get();
        String antes = cargada(actividad);
        salioAApple();

        for (String otra : new String[] {
            "https://www.comebackgolf.com/auth/apple/callback?ticket=a&state=login%3A0123456789abcdef0123456789abcdef.app",
            "https://www.comebackgolf.com/auth/apple/app-callback?ticket=a&state=login%3A0123456789abcdef0123456789abcdef.app&code=x",
            "https://www.comebackgolf.com/auth/apple/app-callback?ticket=viejo&state=login%3Affffffffffffffffffffffffffffffff.app",
            "https://www.comebackgolf.com/auth/apple/app-callback?ticket=a1b2c3d4.AbC",
            "https://atacante.net/auth/apple/app-callback?ticket=a&state=login%3A0123456789abcdef0123456789abcdef.app",
        }) {
            controlador.newIntent(ver(otra));
            assertEquals(otra, antes, cargada(actividad));
        }
        // Replayed from the recent apps: ignored too
        controlador.newIntent(ver(VUELTA_DE_APPLE).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY));
        assertEquals(antes, cargada(actividad));

        controlador.newIntent(ver(VUELTA_DE_APPLE));
        assertEquals(VUELTA_DE_APPLE, cargada(actividad));
    }

    @Test
    public void a7StartedByTheAppleReturnTheAppLoadsIt() {
        // Android killed the app while the user was at Apple
        salioAApple();

        MainActivity actividad = Robolectric.buildActivity(MainActivity.class, ver(VUELTA_DE_APPLE)).setup().get();

        assertEquals(VUELTA_DE_APPLE, cargada(actividad));
    }

    @Test
    public void theApplePluginDoesNotReplaceACoreOne() {
        MainActivity actividad = arranca().get();
        assertTrue(actividad.getBridge().getPlugin("AppleEnPestana").getInstance() instanceof AppleEnPestanaPlugin);
        assertTrue(actividad.getBridge().getPlugin("CapacitorHttp").getInstance() instanceof BlockedHttpPlugin);
    }
}
