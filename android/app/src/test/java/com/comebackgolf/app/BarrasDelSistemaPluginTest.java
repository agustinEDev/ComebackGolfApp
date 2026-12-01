package com.comebackgolf.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.Window;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import com.getcapacitor.PluginCall;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowWebView;

/**
 * The system bars follow the theme the web app shows (1 Dec 2026).
 *
 * The web app picks its theme: the system's by default, or the one chosen with its
 * switch. With an old WebView (before 140) Capacitor leaves the system bars out of
 * the WebView and paints them with the window background; that was always the light
 * one, so in dark mode two light strips showed. With a newer WebView the page goes
 * edge to edge and only the colour of the icons matters.
 *
 *   case | the web asks for          | result
 *   -----|---------------------------|-------------------------------------------
 *   B1   | oscuro                    | background #222D24, light icons on both bars
 *   B2   | claro                     | background #F8F7F2, dark icons on both bars
 *   B3   | anything else, or nothing | rejected, nothing changes
 *   B4   | (before the web speaks)   | the window background follows the system theme
 *   B5   | (start-up)                | the activity registers the plugin
 */
@RunWith(RobolectricTestRunner.class)
@Config(shadows = ShadowServiceWorkerController.class)
public class BarrasDelSistemaPluginTest {

    private MainActivity actividad;
    private BarrasDelSistemaPlugin plugin;

    @Before
    public void arranca() {
        PackageInfo webView = new PackageInfo();
        webView.packageName = "com.google.android.webview";
        webView.versionName = "140.0.0.0";
        ShadowWebView.setCurrentWebViewPackage(webView);
        actividad = Robolectric.buildActivity(MainActivity.class).setup().get();
        plugin = (BarrasDelSistemaPlugin) actividad.getBridge().getPlugin("BarrasDelSistema").getInstance();
    }

    private static PluginCall pide(String tema) {
        PluginCall call = mock(PluginCall.class);
        when(call.getString("tema")).thenReturn(tema);
        return call;
    }

    private void pon(PluginCall call) {
        plugin.ponTema(call);
        ShadowLooper.idleMainLooper();
    }

    private int fondo() {
        Drawable fondo = actividad.getWindow().getDecorView().getBackground();
        return ((ColorDrawable) fondo).getColor();
    }

    private WindowInsetsControllerCompat barras() {
        Window ventana = actividad.getWindow();
        return WindowCompat.getInsetsController(ventana, ventana.getDecorView());
    }

    @Test
    public void elOscuroPintaLasFranjasOscurasYLosIconosClaros() {
        PluginCall call = pide("oscuro");

        pon(call);

        assertEquals(Color.parseColor("#222D24"), fondo());
        assertFalse(barras().isAppearanceLightStatusBars());
        assertFalse(barras().isAppearanceLightNavigationBars());
        verify(call).resolve();
    }

    @Test
    public void elClaroPintaLasFranjasClarasYLosIconosOscuros() {
        pon(pide("oscuro"));
        PluginCall call = pide("claro");

        pon(call);

        assertEquals(Color.parseColor("#F8F7F2"), fondo());
        assertTrue(barras().isAppearanceLightStatusBars());
        assertTrue(barras().isAppearanceLightNavigationBars());
        verify(call).resolve();
    }

    @Test
    public void otraCosaSeRechazaYNoCambiaNada() {
        pon(pide("claro"));

        for (String tema : new String[] { "rojo", "OSCURO", "", null }) {
            PluginCall call = pide(tema);

            pon(call);

            verify(call).reject(anyString());
            verify(call, never()).resolve();
            assertEquals(Color.parseColor("#F8F7F2"), fondo());
            assertTrue(barras().isAppearanceLightStatusBars());
        }
    }

    @Test
    public void laActividadRegistraElPlugin() {
        View raiz = actividad.getWindow().getDecorView();
        assertTrue(raiz != null);
        assertTrue(actividad.getBridge().getPlugin("BarrasDelSistema").getInstance() instanceof BarrasDelSistemaPlugin);
    }

    @Test
    @Config(qualifiers = "notnight")
    public void antesDeQueHableLaWebElFondoEsElClaroConElMovilEnClaro() {
        assertEquals(Color.parseColor("#F8F7F2"), actividad.getColor(R.color.fondo_de_la_ventana));
    }

    @Test
    @Config(qualifiers = "night")
    public void antesDeQueHableLaWebElFondoEsElOscuroConElMovilEnOscuro() {
        assertEquals(Color.parseColor("#222D24"), actividad.getColor(R.color.fondo_de_la_ventana));
    }
}
