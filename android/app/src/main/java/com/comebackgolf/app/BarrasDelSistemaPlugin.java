package com.comebackgolf.app;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Color;
import android.view.Window;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/**
 * The system bars follow the theme the web app shows (1 Dec 2026).
 *
 * The web app picks its theme: the system's by default, or the one chosen with its
 * switch, which Android cannot know. It tells this plugin each time it applies one.
 *
 * With a WebView older than 140, Capacitor keeps the system bars out of the WebView
 * and paints them with the window background, which was always the light one: in
 * dark mode two light strips showed. With a newer WebView the page goes edge to edge
 * and only the colour of the icons matters.
 *
 * Its one method takes one of two words and only changes colours. With those of
 * AvisosDelMovilPlugin, the only methods of ours the web app can call (see the
 * security table in the README).
 */
@CapacitorPlugin(name = "BarrasDelSistema")
public class BarrasDelSistemaPlugin extends Plugin {

    static final int FONDO_CLARO = Color.parseColor("#F8F7F2");
    static final int FONDO_OSCURO = Color.parseColor("#222D24");

    /** The last theme the web app asked for; null until it speaks. */
    private Boolean ultimoOscuro;

    /** `tema`: "claro" or "oscuro", nothing else. */
    @PluginMethod
    public void ponTema(PluginCall call) {
        String tema = call.getString("tema");
        boolean oscuro = "oscuro".equals(tema);
        if (!oscuro && !"claro".equals(tema)) {
            call.reject("tema must be \"claro\" or \"oscuro\"");
            return;
        }
        Activity actividad = getActivity();
        actividad.runOnUiThread(() -> {
            ultimoOscuro = oscuro;
            aplica(actividad, oscuro);
            call.resolve();
        });
    }

    /**
     * Capacitor's own SystemBars plugin repaints the bars from the system theme on
     * every configuration change (rotation, keyboard, font size...), which the app
     * handles without being recreated: without this, a theme chosen against the
     * system one was lost on rotating the phone. Posted, so it runs after it.
     */
    @Override
    protected void handleOnConfigurationChanged(Configuration nuevaConfiguracion) {
        super.handleOnConfigurationChanged(nuevaConfiguracion);
        vuelveAPonerlo();
    }

    /** And on coming back to the app, which SystemBars also repaints. */
    @Override
    protected void handleOnResume() {
        super.handleOnResume();
        vuelveAPonerlo();
    }

    private void vuelveAPonerlo() {
        Activity actividad = getActivity();
        if (actividad == null) {
            return;
        }
        // The theme is read when the repaint runs, not when it is posted: a ponTema
        // already queued would otherwise be undone by the one it replaced (review)
        actividad.getWindow().getDecorView().post(() -> {
            Boolean oscuro = ultimoOscuro;
            if (oscuro != null) {
                aplica(actividad, oscuro);
            }
        });
    }

    static void aplica(Activity actividad, boolean oscuro) {
        Window ventana = actividad.getWindow();
        ventana.getDecorView().setBackgroundColor(oscuro ? FONDO_OSCURO : FONDO_CLARO);
        WindowInsetsControllerCompat barras = WindowCompat.getInsetsController(ventana, ventana.getDecorView());
        // Light icons on the dark theme, dark ones on the light theme
        barras.setAppearanceLightStatusBars(!oscuro);
        barras.setAppearanceLightNavigationBars(!oscuro);
    }
}
