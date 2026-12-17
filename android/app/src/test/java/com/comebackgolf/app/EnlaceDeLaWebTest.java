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
 *   E1   | VIEW https://www.comebackgolf.com/c/<ref of 32> | {ruta: /c/<ref>}
 *   E2   | VIEW .../i/<22>.<22>?x=1#y, or with one         | {ruta: /i/<token>}
 *        | trailing slash, or the host in capitals         |
 *   E3   | the app opens from the link (cold start)        | kept until the web listens;
 *        |                                                 | the start page still loads
 *   E4   | with the app running                            | at once, no page load
 *   E5   | another host, http, any port (also :443), user, | none: the app stays where it
 *        | other path, a token of another shape, not VIEW, | is (DECISIÓN: never to the
 *        | no data                                         | browser)
 *   E6   | replayed from the recent apps                   | none
 *   E7   | the activity recreated (saved state)            | none
 *   E9   | recreated before the web listened               | the pending link, once, when
 *        |                                                 | it listens
 *   E10  | recreated after the web got it                  | none again
 *   E8   | a link that also carries a `route` extra, or    | the link: the extra is not
 *        | Chrome's extras (browser_fallback_url)          | even read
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
    }

    @Test
    public void unaBarraFinalYElHostEnMayusculasValen() {
        assertEquals("/c/" + REF, EnlaceDeLaWeb.de(enlace(SITIO + "/c/" + REF + "/"), SITIO));
        assertEquals("/i/" + TOKEN, EnlaceDeLaWeb.de(enlace(SITIO + "/i/" + TOKEN + "/?x=1"), SITIO));
        assertEquals("/c/" + REF, EnlaceDeLaWeb.de(enlace("https://WWW.ComebackGolf.COM/c/" + REF), SITIO));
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
            "https://www.comebackgolf.com:443/c/" + REF,
            "https://www.comebackgolf.com:99999/c/" + REF,
            "https://www.comebackgolf.com:/c/" + REF,
            "https://www.comebackgolf.com:abc/c/" + REF,
            "https://u@www.comebackgolf.com/c/" + REF,
            "comebackgolf://c/" + REF,
        }) {
            assertNull(direccion, EnlaceDeLaWeb.de(enlace(direccion), SITIO));
        }
        assertNull(EnlaceDeLaWeb.de(enlace(SITIO + "/c/" + REF), null));
        // A site with a port (a development server) takes no links, with or without it
        assertNull(EnlaceDeLaWeb.de(enlace("https://localhost:8443/c/" + REF), "https://localhost:8443"));
        assertNull(EnlaceDeLaWeb.de(enlace("https://localhost/c/" + REF), "https://localhost:8443"));
        // Nor a site whose authority carries any port, also an empty or overflowing one
        assertNull(EnlaceDeLaWeb.de(enlace(SITIO + "/c/" + REF), "https://www.comebackgolf.com:"));
        assertNull(EnlaceDeLaWeb.de(enlace(SITIO + "/c/" + REF), "https://www.comebackgolf.com:99999"));
        // Nor a site written with a user
        assertNull(EnlaceDeLaWeb.de(enlace(SITIO + "/c/" + REF), "https://u@www.comebackgolf.com"));
        assertNull(EnlaceDeLaWeb.de(enlace("http://www.comebackgolf.com/c/" + REF), "http://www.comebackgolf.com"));
        assertNull(EnlaceDeLaWeb.de(null, SITIO));
        assertNull(EnlaceDeLaWeb.de(new Intent(Intent.ACTION_VIEW), SITIO));
        assertNull(EnlaceDeLaWeb.de(new Intent(Intent.ACTION_SEND, Uri.parse(SITIO + "/c/" + REF)), SITIO));
    }

    @Test
    public void soloLaFormaExactaDeCadaPagina() {
        String otraRef = REF.substring(1);
        for (String camino : new String[] {
            "/", "/c/", "/i/", "/c", "/dashboard", "/x/" + REF, "/C/" + REF,
            "/c/" + REF + "//", "/c/" + REF + "/x", "//c/" + REF, "/c//" + REF,
            "/c/" + otraRef, "/c/" + REF + "a", "/c/" + TOKEN, "/i/" + REF,
            "/i/" + TOKEN.substring(1), "/i/" + TOKEN + "a", "/i/" + TOKEN.replace('.', '_'),
            "/c/" + otraRef + "%2e", "/auth/google/app-callback",
        }) {
            assertNull(camino, EnlaceDeLaWeb.de(enlace(SITIO + camino), SITIO));
        }
    }

    @Test
    public void lasFormasSonLasDeLaWeb() {
        // The web: CompartidoToken.js and InviteLinkToken.js (also the Worker's), and iOS
        assertEquals("[A-Za-z0-9_-]{32}", EnlaceDeLaWeb.FORMA_DEL_COMPARTIDO);
        assertEquals("[A-Za-z0-9_-]{22}\\.[A-Za-z0-9_-]{22}", EnlaceDeLaWeb.FORMA_DE_LA_INVITACION);
    }

    @Test
    public void unEnlaceNoLeeElExtraDeUnAviso() {
        Intent conExtra = enlace(SITIO + "/c/" + REF).putExtra("route", "/dashboard");
        assertNull(AvisoTocado.de(conExtra));
        assertEquals("/c/" + REF, EnlaceDeLaWeb.de(conExtra, SITIO));
    }

    @Test
    public void elEnlaceGanaAlExtraYALosExtrasDeChrome() {
        ActivityController<MainActivity> controlador = Robolectric.buildActivity(MainActivity.class).setup();
        PluginCall oyente = oyente();
        escucha(controlador.get(), oyente);

        controlador.newIntent(
            enlace(SITIO + "/c/" + REF)
                .putExtra("route", "/dashboard")
                .putExtra("browser_fallback_url", SITIO + "/c/" + REF)
                .putExtra("com.android.browser.application_id", "com.android.chrome")
        );
        HiloDeLosPlugins.drena(controlador.get().getBridge());

        assertEquals("/c/" + REF, ruta(oyente));
    }

    @Test
    public void enFrioElEnlaceGanaAlExtra() {
        ActivityController<MainActivity> controlador = Robolectric.buildActivity(
            MainActivity.class,
            enlace(SITIO + "/i/" + TOKEN).putExtra("route", "/dashboard")
        ).setup();
        PluginCall oyente = oyente();

        escucha(controlador.get(), oyente);

        assertEquals("/i/" + TOKEN, ruta(oyente));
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

    @Test
    public void unEnlaceSinEntregarSobreviveAUnaRecreacionYLlegaUnaVez() {
        ActivityController<MainActivity> controlador =
            Robolectric.buildActivity(MainActivity.class, enlace(SITIO + "/c/" + REF)).setup();
        HiloDeLosPlugins.drena(controlador.get().getBridge());

        controlador.recreate();
        PluginCall oyente = oyente();
        escucha(controlador.get(), oyente);

        assertEquals("/c/" + REF, ruta(oyente));
    }

    @Test
    public void unEnlaceYaEntregadoNoSeRepiteTrasRecrear() {
        ActivityController<MainActivity> controlador = Robolectric.buildActivity(MainActivity.class).setup();
        PluginCall antes = oyente();
        escucha(controlador.get(), antes);
        controlador.newIntent(enlace(SITIO + "/i/" + TOKEN));
        HiloDeLosPlugins.drena(controlador.get().getBridge());
        assertEquals("/i/" + TOKEN, ruta(antes));

        controlador.recreate();
        PluginCall despues = oyente();
        escucha(controlador.get(), despues);

        verify(despues, never()).resolve(any());
    }

    @Test
    public void unEnlaceEntregadoTrasLaRecreacionNoSeRepiteEnLaSiguiente() {
        ActivityController<MainActivity> controlador =
            Robolectric.buildActivity(MainActivity.class, enlace(SITIO + "/c/" + REF)).setup();
        HiloDeLosPlugins.drena(controlador.get().getBridge());
        controlador.recreate();
        PluginCall primero = oyente();
        escucha(controlador.get(), primero);
        assertEquals("/c/" + REF, ruta(primero));

        controlador.recreate();
        PluginCall segundo = oyente();
        escucha(controlador.get(), segundo);

        verify(segundo, never()).resolve(any());
    }
}
