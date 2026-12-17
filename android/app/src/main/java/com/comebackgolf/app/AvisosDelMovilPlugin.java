package com.comebackgolf.app;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Push notifications and the icon number (web ADR-018, API ADR-063).
 *
 * The web app asks for the permission, hands the token to the API, keeps the icon
 * number and opens the screen of a tapped notification; this plugin is the system
 * side of each, with the names the web app uses
 * (`globalThis.Capacitor.Plugins.AvisosDelMovil`):
 *
 * - `estado()`: `{permiso}`, «concedido», «denegado» or «sin_preguntar»; never asks.
 * - `pide()`: asks the system the first time (Android 13 and later; before, the system
 *   grants it) and, granted, adds the FCM token: `{permiso, token?, plataforma}`.
 * - `ponNumero({numero})`: 0 to 99. Android has no icon number of its own: launchers
 *   show the notifications waiting (with the number the API puts on each). 0 removes
 *   them, so the dot or number goes away.
 * - `abreAjustes()`: the app's notification settings.
 * - event `avisoTocado` `{ruta}`: a tapped notification, kept until the web app listens
 *   when the tap opened the app (MainActivity hands it over).
 *
 * Without a Firebase configuration in the build there is no push: «denegado» and no
 * token. Nothing it handles is logged, and Capacitor's own logging, which would print
 * every call and the token on its way to the page, is off (`android.loggingBehavior`).
 */
@CapacitorPlugin(
    name = "AvisosDelMovil",
    permissions = { @Permission(alias = AvisosDelMovilPlugin.AVISOS, strings = { Manifest.permission.POST_NOTIFICATIONS }) }
)
public class AvisosDelMovilPlugin extends Plugin {

    static final String AVISOS = "avisos";
    static final String EVENTO = "avisoTocado";
    static final String CONCEDIDO = "concedido";
    static final String DENEGADO = "denegado";
    static final String SIN_PREGUNTAR = "sin_preguntar";
    static final String PLATAFORMA = "ANDROID";
    static final int MAXIMO_DEL_NUMERO = 99;
    /** How long `pide` waits for the FCM token before it fails. */
    static final long ESPERA_DEL_TOKEN_MS = 20_000L;

    /** Firebase in the app; a fake in the tests. */
    static FuenteDelToken fuente = new TokenDeFirebase();

    private final Handler principal = new Handler(Looper.getMainLooper());

    @Override
    public void load() {
        // Before any notification: Firebase shows the background ones on its channel
        CanalDeAvisos.crea(getContext());
    }

    @PluginMethod
    public void estado(PluginCall call) {
        call.resolve(respuesta(permiso()));
    }

    @PluginMethod
    public void pide(PluginCall call) {
        String permiso = permiso();
        if (SIN_PREGUNTAR.equals(permiso)) {
            requestPermissionForAlias(AVISOS, call, "trasPreguntar");
            return;
        }
        sigue(call, permiso);
    }

    @PermissionCallback
    private void trasPreguntar(PluginCall call) {
        sigue(call, permiso());
    }

    @PluginMethod
    public void ponNumero(PluginCall call) {
        Integer numero = call.getInt("numero");
        if (numero == null || numero < 0 || numero > MAXIMO_DEL_NUMERO) {
            call.reject("numero must be an integer from 0 to " + MAXIMO_DEL_NUMERO);
            return;
        }
        if (numero == 0) {
            CanalDeAvisos.vacia(getContext());
        }
        call.resolve();
    }

    @PluginMethod
    public void abreAjustes(PluginCall call) {
        Activity actividad = getActivity();
        String paquete = getContext().getPackageName();
        // Plugin methods run on a thread of the bridge: activities start on the UI one
        actividad.runOnUiThread(() -> {
            try {
                actividad.startActivity(ajustes(paquete));
            } catch (ActivityNotFoundException sinAjustesDeAvisos) {
                try {
                    actividad.startActivity(ajustesDeLaApp(paquete));
                } catch (ActivityNotFoundException sinAjustes) {
                    call.reject("The settings could not be opened");
                    return;
                }
            }
            call.resolve();
        });
    }

    /**
     * A tapped notification: to the page now, or kept until it listens. AvisoTocado
     * already checked the route; checked again here only as a safety net.
     */
    void tocado(String ruta) {
        if (!AvisoTocado.esRuta(ruta)) {
            return;
        }
        JSObject datos = new JSObject();
        datos.put("ruta", ruta);
        // On the plugin thread, where the page's addListener runs: one after the other,
        // so a tap is never lost between keeping it and the listener arriving
        getBridge().execute(() -> notifyListeners(EVENTO, datos, true));
    }

    /**
     * Whether the web app listens to taps: Capacitor hands what it kept to the first
     * listener, so from then on nothing handed over is waiting (MainActivity, links)
     */
    boolean escuchaLaWeb() {
        return hasListeners(EVENTO);
    }

    private String permiso() {
        Context contexto = getContext();
        if (!fuente.configurada(contexto)) {
            return DENEGADO;
        }
        return permisoDe(
            Build.VERSION.SDK_INT,
            getPermissionState(AVISOS),
            CanalDeAvisos.puedeAvisar(contexto, CanalDeAvisos.ID)
        );
    }

    /**
     * Before Android 13 there is no question: notifications are on unless switched off.
     * From 13, «sin_preguntar» only while the system has never answered: once it said no
     * (also «ask again later»), the web app points to the settings and never asks.
     */
    static String permisoDe(int sdk, PermissionState estado, boolean activados) {
        if (sdk < Build.VERSION_CODES.TIRAMISU || estado == PermissionState.GRANTED) {
            return activados ? CONCEDIDO : DENEGADO;
        }
        return estado == PermissionState.PROMPT ? SIN_PREGUNTAR : DENEGADO;
    }

    /** The app's notification settings; Android 7 only has the app's page. */
    static Intent ajustes(String paquete) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return ajustesDeLaApp(paquete);
        }
        return new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, paquete);
    }

    static Intent ajustesDeLaApp(String paquete) {
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", paquete, null));
    }

    private void sigue(PluginCall call, String permiso) {
        if (!CONCEDIDO.equals(permiso)) {
            call.resolve(respuesta(permiso));
            return;
        }
        // One answer per call: the token, a failure or the end of the wait
        AtomicBoolean contestada = new AtomicBoolean();
        Runnable tarde = () -> {
            if (contestada.compareAndSet(false, true)) {
                call.reject("The push token did not arrive in time", "tiempo");
            }
        };
        principal.postDelayed(tarde, ESPERA_DEL_TOKEN_MS);
        fuente.pide(
            new FuenteDelToken.Respuesta() {
                @Override
                public void token(String token) {
                    if (!contestada.compareAndSet(false, true)) {
                        return;
                    }
                    principal.removeCallbacks(tarde);
                    if (token == null || token.isEmpty()) {
                        call.reject("No push token", "fallo");
                        return;
                    }
                    JSObject datos = respuesta(CONCEDIDO);
                    datos.put("token", token);
                    call.resolve(datos);
                }

                @Override
                public void fallo() {
                    if (contestada.compareAndSet(false, true)) {
                        principal.removeCallbacks(tarde);
                        call.reject("No push token", "fallo");
                    }
                }
            }
        );
    }

    private static JSObject respuesta(String permiso) {
        JSObject datos = new JSObject();
        datos.put("permiso", permiso);
        datos.put("plataforma", PLATAFORMA);
        return datos;
    }
}
