package com.comebackgolf.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Bundle;
import com.getcapacitor.JSObject;
import com.getcapacitor.PluginCall;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowWebView;

/**
 * A share or an invite link opens its page in the app (app 1.3, web ADR-020): the App
 * Link of www reaches the web app as the route of a tapped notification.
 *
 *   case | Intent                                          | event `avisoTocado`
 *   -----|-------------------------------------------------|-----------------------------
 *   E1   | VIEW https://www.comebackgolf.com/c/<ref>       | {ruta: /c/<ref>}
 *   E2   | VIEW .../i/<token>?x=1#y                        | {ruta: /i/<token>}
 *   E3   | the app opens from the link (cold start)        | kept until the web listens;
 *        |                                                 | the start page still loads
 *   E4   | with the app running                            | at once, no page load
 *   E5   | another host, http, port, user, other path,     | none
 *        | bad token, not VIEW, no data                    |
 *   E6   | replayed from the recent apps                   | none
 *   E7   | the activity recreated (saved state)            | none
 */
@RunWith(RobolectricTestRunner.class)
@Config(shadows = ShadowServiceWorkerController.class)
public class EnlaceDeLaWebTest {

    private static final String SITIO = "https://www.comebackgolf.com";
    private static final String REF = "AbCdEfGhIjKlMnOpQrStUvWxYz012-_9";
    private static final String TOKEN = "AbCdEfGhIjKlMnOpQrSt-_.AbCdEfGhIjKlMnOpQrSt-_";

    @Before
    public void unWebViewModerno() {
        PackageInfo webView = new PackageInfo();
        webView.packageName = "com.google.android.webview";
        webView.versionName = "140.0.0.0";
        ShadowWebView.setCurrentWebViewPackage(webView);
    }

    private static Intent enlace(String direccion) {
        return new Intent(Intent.ACTION_VIEW, Uri.parse(direccion), RuntimeEnvironment.getApplication(), MainActivity.class);
    }

    private static PluginCall oyente() {
        PluginCall call = mock(PluginCall.class);
        when(call.getString("eventName")).thenReturn("avisoTocado");
        return call;
    }

    private static AvisosDelMovilPlugin plugin(MainActivity actividad) {
        return (AvisosDelMovilPlugin) actividad.getBridge().getPlugin("AvisosDelMovil").getInstance();
    }

    private static void escucha(MainActivity actividad, PluginCall oyente) {
        HiloDeLosPlugins.drena(actividad.getBridge());
        HiloDeLosPlugins.enElHilo(actividad.getBridge(), () -> plugin(actividad).addListener(oyente));
    }

    private static String ruta(PluginCall oyente) {
        ArgumentCaptor<JSObject> datos = ArgumentCaptor.forClass(JSObject.class);
        verify(oyente).resolve(datos.capture());
        return datos.getValue().getString("ruta");
    }

    @Test
    public void laRutaDeUnCompartidoYDeUnaInvitacion() {
        assertEquals("/c/" + REF, EnlaceDeLaWeb.de(enlace(SITIO + "/c/" + REF), SITIO));
        assertEquals("/i/" + TOKEN, EnlaceDeLaWeb.de(enlace(SITIO + "/i/" + TOKEN + "?x=1#y"), SITIO));
        assertEquals("/i/-a.b_c", EnlaceDeLaWeb.de(enlace(SITIO + "/i/-a.b_c"), SITIO));
        assertEquals("/c/" + "a".repeat(128), EnlaceDeLaWeb.de(enlace(SITIO + "/c/" + "a".repeat(128)), SITIO));
    }

    @Test
    public void soloElSitioPorHttpsSinUsuarioNiPuerto() {
        for (String direccion : new String[] {
            "https://comebackgolf.com/c/" + REF,
            "https://app.comebackgolf.com/c/" + REF,
            "https://evil.example/c/" + REF,
            "https://www.comebackgolf.com.evil.example/c/" + REF,
            "http://www.comebackgolf.com/c/" + REF,
            "https://www.comebackgolf.com:8443/c/" + REF,
            "https://u@www.comebackgolf.com/c/" + REF,
            "comebackgolf://c/" + REF,
        }) {
            assertNull(direccion, EnlaceDeLaWeb.de(enlace(direccion), SITIO));
        }
        assertNull(EnlaceDeLaWeb.de(enlace(SITIO + "/c/" + REF), null));
        assertNull(EnlaceDeLaWeb.de(null, SITIO));
        assertNull(EnlaceDeLaWeb.de(new Intent(Intent.ACTION_VIEW), SITIO));
        assertNull(EnlaceDeLaWeb.de(new Intent(Intent.ACTION_SEND, Uri.parse(SITIO + "/c/" + REF)), SITIO));
    }

    @Test
    public void soloLaPaginaDeUnCompartidoODeUnaInvitacion() {
        for (String camino : new String[] {
            "/", "/c/", "/i/", "/c", "/dashboard", "/x/" + REF, "/C/" + REF,
            "/c/" + REF + "/", "/c/" + REF + "/x", "//c/" + REF, "/c//" + REF,
            "/c/.", "/c/..", "/c/.x", "/c/%2e%2e", "/c/a%2Fb", "/c/a%5Cb",
            "/auth/google/app-callback", "/c/" + "a".repeat(129),
        }) {
            assertNull(camino, EnlaceDeLaWeb.de(enlace(SITIO + camino), SITIO));
        }
    }

    @Test
    public void elEnlaceQueAbreLaAppEsperaAQueLaWebEscuche() {
        ActivityController<MainActivity> controlador =
            Robolectric.buildActivity(MainActivity.class, enlace(SITIO + "/c/" + REF)).setup();
        PluginCall oyente = oyente();

        escucha(controlador.get(), oyente);

        assertEquals("/c/" + REF, ruta(oyente));
        // The app starts where it always does; the web app goes to the page
        assertEquals(SITIO + "/start", controlador.get().getBridge().getWebView().getUrl());
    }

    @Test
    public void conLaAppAbiertaElEnlaceLlegaYNoCargaNada() {
        ActivityController<MainActivity> controlador = Robolectric.buildActivity(MainActivity.class).setup();
        PluginCall oyente = oyente();
        escucha(controlador.get(), oyente);
        String antes = controlador.get().getBridge().getWebView().getUrl();

        controlador.newIntent(enlace(SITIO + "/i/" + TOKEN));
        HiloDeLosPlugins.drena(controlador.get().getBridge());

        assertEquals("/i/" + TOKEN, ruta(oyente));
        assertEquals(antes, controlador.get().getBridge().getWebView().getUrl());
    }

    @Test
    public void unEnlaceAjenoODesdeLasRecientesNoAvisa() {
        ActivityController<MainActivity> controlador = Robolectric.buildActivity(MainActivity.class).setup();
        PluginCall oyente = oyente();
        escucha(controlador.get(), oyente);

        controlador.newIntent(enlace("https://evil.example/c/" + REF));
        controlador.newIntent(enlace(SITIO + "/dashboard"));
        controlador.newIntent(enlace(SITIO + "/c/" + REF).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY));
        HiloDeLosPlugins.drena(controlador.get().getBridge());

        verify(oyente, never()).resolve(any());
    }

    @Test
    public void alRecrearLaActividadNoSeRepiteElEnlace() {
        ActivityController<MainActivity> controlador =
            Robolectric.buildActivity(MainActivity.class, enlace(SITIO + "/c/" + REF)).setup(new Bundle());
        PluginCall oyente = oyente();

        escucha(controlador.get(), oyente);

        verify(oyente, never()).resolve(any());
    }

    @Test
    public void trasRecrearlaUnEnlaceNuevoSiLlega() {
        ActivityController<MainActivity> controlador =
            Robolectric.buildActivity(MainActivity.class, enlace(SITIO + "/c/" + REF)).setup(new Bundle());
        PluginCall oyente = oyente();
        escucha(controlador.get(), oyente);

        controlador.newIntent(enlace(SITIO + "/i/" + TOKEN));
        HiloDeLosPlugins.drena(controlador.get().getBridge());

        assertEquals("/i/" + TOKEN, ruta(oyente));
    }
}
