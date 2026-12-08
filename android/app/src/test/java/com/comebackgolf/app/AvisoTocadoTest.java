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
import android.os.BadParcelableException;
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
 * A tapped notification opens its screen (web ADR-018): the route travels as the
 * `route` extra of the Intent that opens the app.
 *
 *   case | Intent                                          | event `avisoTocado`
 *   -----|-------------------------------------------------|-----------------------------
 *   T1   | the app opens from a tap (cold start)           | {ruta}, kept until the web
 *        |                                                 | listens
 *   T2   | a tap with the app running                      | {ruta}
 *   T3   | route missing, empty, not a string, no leading /| none
 *   T4   | replayed from the recent apps                   | none
 *   T5   | the activity recreated (saved state)            | none
 *   T6   | the cold start Intent, once its extras dropped  | none (Capacitor sees no extra)
 */
@RunWith(RobolectricTestRunner.class)
@Config(shadows = ShadowServiceWorkerController.class)
public class AvisoTocadoTest {

    @Before
    public void unWebViewModerno() {
        PackageInfo webView = new PackageInfo();
        webView.packageName = "com.google.android.webview";
        webView.versionName = "140.0.0.0";
        ShadowWebView.setCurrentWebViewPackage(webView);
    }

    private static Intent toque(Object ruta) {
        Intent intent = new Intent(RuntimeEnvironment.getApplication(), MainActivity.class);
        Bundle extras = new Bundle();
        if (ruta instanceof String) {
            extras.putString("route", (String) ruta);
        } else if (ruta instanceof Integer) {
            extras.putInt("route", (Integer) ruta);
        }
        extras.putString("google.message_id", "0:1");
        return intent.putExtras(extras);
    }

    private static PluginCall oyente() {
        PluginCall call = mock(PluginCall.class);
        when(call.getString("eventName")).thenReturn("avisoTocado");
        return call;
    }

    private static AvisosDelMovilPlugin plugin(MainActivity actividad) {
        return (AvisosDelMovilPlugin) actividad.getBridge().getPlugin("AvisosDelMovil").getInstance();
    }

    /** Whatever the activity handed over has run, then the page listens, on the plugin thread. */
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
    public void laRutaDelToque() {
        assertEquals("/competitions/7", AvisoTocado.de(toque("/competitions/7")));
        assertEquals("/", AvisoTocado.de(toque("/")));
    }

    @Test
    public void loQueNoEsUnaRutaNoEsUnToque() {
        assertNull(AvisoTocado.de(null));
        assertNull(AvisoTocado.de(new Intent()));
        assertNull(AvisoTocado.de(toque(null)));
        assertNull(AvisoTocado.de(toque("")));
        assertNull(AvisoTocado.de(toque("competitions/7")));
        assertNull(AvisoTocado.de(toque("https://evil.example/")));
        assertNull(AvisoTocado.de(toque(7)));
        // Another host for the router, or a backslash a browser reads as a slash
        assertNull(AvisoTocado.de(toque("//evil.example/")));
        assertNull(AvisoTocado.de(toque("/\\evil.example")));
        assertNull(AvisoTocado.de(toque("/matches\\9")));
        // Control characters, and anything longer than a path of the site can be
        assertNull(AvisoTocado.de(toque("/\t/x")));
        assertNull(AvisoTocado.de(toque("/\n/x")));
        assertNull(AvisoTocado.de(toque("/x\u007f")));
        assertNull(AvisoTocado.de(toque("/x\u0000")));
        assertNull(AvisoTocado.de(toque("/" + "a".repeat(512))));
        assertEquals("/" + "a".repeat(511), AvisoTocado.de(toque("/" + "a".repeat(511))));
    }

    @Test
    public void unExtraQueNoSeLeeNoRompeLaApp() {
        // Another app can send a Parcelable or Serializable of its own: reading the extras
        // then throws (BadParcelableException), and the app must not crash
        Intent intent = mock(Intent.class);
        when(intent.getStringExtra("route")).thenThrow(new BadParcelableException("ajeno"));
        when(intent.getExtras()).thenThrow(new BadParcelableException("ajeno"));

        assertNull(AvisoTocado.de(intent));
    }

    @Test
    public void unToqueRepetidoDesdeLasRecientesNoCuenta() {
        Intent intent = toque("/competitions/7").addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY);
        assertNull(AvisoTocado.de(intent));
    }

    @Test
    public void elToqueQueAbreLaAppEsperaAQueLaWebEscuche() {
        ActivityController<MainActivity> controlador = Robolectric.buildActivity(MainActivity.class, toque("/matches/3")).setup();
        PluginCall oyente = oyente();

        escucha(controlador.get(), oyente);

        assertEquals("/matches/3", ruta(oyente));
        // Capacitor never sees the extra
        assertNull(controlador.get().getIntent().getExtras());
    }

    @Test
    public void conLaAppAbiertaElToqueLlegaYNoCargaNada() {
        ActivityController<MainActivity> controlador = Robolectric.buildActivity(MainActivity.class).setup();
        PluginCall oyente = oyente();
        escucha(controlador.get(), oyente);
        String antes = controlador.get().getBridge().getWebView().getUrl();

        controlador.newIntent(toque("/matches/4"));
        HiloDeLosPlugins.drena(controlador.get().getBridge());

        assertEquals("/matches/4", ruta(oyente));
        assertEquals(antes, controlador.get().getBridge().getWebView().getUrl());
    }

    @Test
    public void conLaAppAbiertaUnaRutaMalaNoAvisa() {
        ActivityController<MainActivity> controlador = Robolectric.buildActivity(MainActivity.class).setup();
        PluginCall oyente = oyente();
        escucha(controlador.get(), oyente);

        controlador.newIntent(toque("matches/4"));
        controlador.newIntent(toque("/matches/4").addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY));
        HiloDeLosPlugins.drena(controlador.get().getBridge());

        verify(oyente, never()).resolve(any());
    }

    @Test
    public void alRecrearLaActividadNoSeRepiteElToque() {
        ActivityController<MainActivity> controlador = Robolectric.buildActivity(MainActivity.class, toque("/matches/3"))
            .setup(new Bundle());
        PluginCall oyente = oyente();

        escucha(controlador.get(), oyente);

        verify(oyente, never()).resolve(any());
    }

    @Test
    public void desdeLasRecientesLaAppNoRepiteElToque() {
        Intent intent = toque("/matches/3").addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY);
        ActivityController<MainActivity> controlador = Robolectric.buildActivity(MainActivity.class, intent).setup();
        PluginCall oyente = oyente();

        escucha(controlador.get(), oyente);

        verify(oyente, never()).resolve(any());
    }
}
