package com.comebackgolf.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.provider.Settings;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.PluginCall;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowWebView;
import org.robolectric.util.ReflectionHelpers;

/**
 * The `AvisosDelMovil` plugin on Android (web ADR-018, API ADR-063).
 *
 *   case | situation                                     | result
 *   -----|-----------------------------------------------|----------------------------------------
 *   P1   | no google-services.json (no FirebaseApp)      | estado and pide: «denegado», no token,
 *        |                                               | no question
 *   P2   | Android 13+, never asked                      | «sin_preguntar»; pide asks the system
 *   P3   | Android 13+, granted                          | «concedido»; pide: FCM token, ANDROID,
 *        |                                               | no entorno
 *   P4   | Android 13+, denied (or «ask later»)          | «denegado»; pide does not ask
 *   P5   | Android 12 and older                          | what the system says, never a question
 *   P6   | the question answered yes / no                | token / «denegado»
 *   P7   | the token does not come (20 s), fails, empty  | rejected, once
 *   P8   | ponNumero 0                                   | every notification of the app removed
 *   P9   | ponNumero 1..99                               | nothing removed (no icon number on
 *        |                                               | Android but the notifications)
 *   P10  | ponNumero -1, 100, missing                    | rejected
 *   P11  | abreAjustes                                   | the app's notification settings; on
 *        |                                               | Android 7, or without them, its page
 *   P12  | a tap before the web listens                  | kept, delivered when it listens
 *   P13  | a tap with no route or not starting with /    | nothing
 *   P14  | (start-up)                                    | the channel «Avisos de Comeback Golf»
 */
@RunWith(RobolectricTestRunner.class)
@Config(shadows = ShadowServiceWorkerController.class)
public class AvisosDelMovilPluginTest {

    /** A token source the tests answer by hand. */
    static final class FuenteFalsa implements FuenteDelToken {

        boolean configurada = true;
        final List<Respuesta> pedidas = new ArrayList<>();

        @Override
        public boolean configurada(Context contexto) {
            return configurada;
        }

        @Override
        public void pide(Respuesta respuesta) {
            pedidas.add(respuesta);
        }
    }

    private MainActivity actividad;
    private AvisosDelMovilPlugin plugin;
    private FuenteFalsa fuente;

    @Before
    public void arranca() {
        PackageInfo webView = new PackageInfo();
        webView.packageName = "com.google.android.webview";
        webView.versionName = "140.0.0.0";
        ShadowWebView.setCurrentWebViewPackage(webView);
        fuente = new FuenteFalsa();
        AvisosDelMovilPlugin.fuente = fuente;
        actividad = Robolectric.buildActivity(MainActivity.class).setup().get();
        plugin = (AvisosDelMovilPlugin) actividad.getBridge().getPlugin("AvisosDelMovil").getInstance();
    }

    @After
    public void firebaseDeVerdad() {
        AvisosDelMovilPlugin.fuente = new TokenDeFirebase();
    }

    private Application app() {
        return RuntimeEnvironment.getApplication();
    }

    private void concede() {
        shadowOf(app()).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
    }

    private static PluginCall llamada() {
        return mock(PluginCall.class);
    }

    private static JSObject resuelto(PluginCall call) {
        ArgumentCaptor<JSObject> datos = ArgumentCaptor.forClass(JSObject.class);
        verify(call).resolve(datos.capture());
        return datos.getValue();
    }

    private static PluginCall conNumero(Integer numero) {
        PluginCall call = mock(PluginCall.class);
        when(call.getInt("numero")).thenReturn(numero);
        return call;
    }

    // P1

    @Test
    public void sinFirebaseNoHayAvisosYNoSePregunta() {
        fuente.configurada = false;
        concede();
        PluginCall estado = llamada();
        PluginCall pide = llamada();

        plugin.estado(estado);
        plugin.pide(pide);

        assertEquals("denegado", resuelto(estado).getString("permiso"));
        JSObject respuesta = resuelto(pide);
        assertEquals("denegado", respuesta.getString("permiso"));
        assertEquals("ANDROID", respuesta.getString("plataforma"));
        assertFalse(respuesta.has("token"));
        assertTrue(fuente.pedidas.isEmpty());
        assertNull(shadowOf(actividad).getLastRequestedPermission());
    }

    @Test
    public void conLaAppDeVerdadSinGoogleServicesNoHayFirebase() {
        // The build of the CI and of the tests has no google-services.json
        AvisosDelMovilPlugin.fuente = new TokenDeFirebase();
        PluginCall estado = llamada();

        plugin.estado(estado);

        assertEquals("denegado", resuelto(estado).getString("permiso"));
    }

    // P2

    @Test
    public void sinPreguntarTodaviaLoDiceYPideLlamaAlSistema() {
        PluginCall estado = llamada();
        plugin.estado(estado);
        assertEquals("sin_preguntar", resuelto(estado).getString("permiso"));

        PluginCall pide = llamada();
        plugin.pide(pide);

        ShadowActivity.PermissionsRequest pregunta = shadowOf(actividad).getLastRequestedPermission();
        assertNotNull(pregunta);
        assertEquals(1, pregunta.requestedPermissions.length);
        assertEquals(Manifest.permission.POST_NOTIFICATIONS, pregunta.requestedPermissions[0]);
        // No answer until the person answers
        verify(pide, never()).resolve(any());
        assertTrue(fuente.pedidas.isEmpty());
    }

    // P3

    @Test
    public void concedidoDaElTokenDeFirebaseSinEntorno() {
        concede();
        PluginCall estado = llamada();
        plugin.estado(estado);
        assertEquals("concedido", resuelto(estado).getString("permiso"));

        PluginCall pide = llamada();
        plugin.pide(pide);
        assertEquals(1, fuente.pedidas.size());
        fuente.pedidas.get(0).token("fcm-token_123:abc");

        JSObject respuesta = resuelto(pide);
        assertEquals("concedido", respuesta.getString("permiso"));
        assertEquals("fcm-token_123:abc", respuesta.getString("token"));
        assertEquals("ANDROID", respuesta.getString("plataforma"));
        assertFalse(respuesta.has("entorno"));
        assertNull(shadowOf(actividad).getLastRequestedPermission());
    }

    // P4 and P5: the rule, for every Android version

    @Test
    public void elPermisoComoLoLeeLaWeb() {
        int t = Build.VERSION_CODES.TIRAMISU;
        assertEquals("concedido", AvisosDelMovilPlugin.permisoDe(t, PermissionState.GRANTED, true));
        assertEquals("sin_preguntar", AvisosDelMovilPlugin.permisoDe(t, PermissionState.PROMPT, true));
        assertEquals("denegado", AvisosDelMovilPlugin.permisoDe(t, PermissionState.DENIED, true));
        assertEquals("denegado", AvisosDelMovilPlugin.permisoDe(t, PermissionState.PROMPT_WITH_RATIONALE, true));
        assertEquals("denegado", AvisosDelMovilPlugin.permisoDe(t, null, true));
        // Granted but switched off in the settings
        assertEquals("denegado", AvisosDelMovilPlugin.permisoDe(t, PermissionState.GRANTED, false));
        // Android 12 and older: no question, whatever Capacitor says of a permission that
        // does not exist there
        int s = Build.VERSION_CODES.S_V2;
        assertEquals("concedido", AvisosDelMovilPlugin.permisoDe(s, PermissionState.PROMPT, true));
        assertEquals("denegado", AvisosDelMovilPlugin.permisoDe(s, PermissionState.PROMPT, false));
        assertEquals("concedido", AvisosDelMovilPlugin.permisoDe(Build.VERSION_CODES.N, PermissionState.DENIED, true));
    }

    @Test
    public void denegadoNoPreguntaNiPideToken() {
        // What Capacitor keeps once the system answered «don't ask again»
        app().getSharedPreferences("PluginPermStates", Context.MODE_PRIVATE)
            .edit()
            .putString(Manifest.permission.POST_NOTIFICATIONS, PermissionState.DENIED.toString())
            .commit();
        PluginCall pide = llamada();

        plugin.pide(pide);

        assertEquals("denegado", resuelto(pide).getString("permiso"));
        assertNull(shadowOf(actividad).getLastRequestedPermission());
        assertTrue(fuente.pedidas.isEmpty());
    }

    @Test
    public void concedidoPeroApagadoEnLosAjustesEsDenegado() {
        concede();
        shadowOf(app().getSystemService(NotificationManager.class)).setNotificationsEnabled(false);
        PluginCall estado = llamada();

        plugin.estado(estado);

        assertEquals("denegado", resuelto(estado).getString("permiso"));
    }

    /** The person switched one channel off in the settings (importance «none»). */
    static void apagaElCanal(String id) {
        NotificationManager gestor = RuntimeEnvironment.getApplication().getSystemService(NotificationManager.class);
        gestor.deleteNotificationChannel(id);
        gestor.createNotificationChannel(new NotificationChannel(id, id, NotificationManager.IMPORTANCE_NONE));
    }

    @Test
    public void conElCanalDeAvisosApagadoEsDenegado() {
        concede();
        apagaElCanal(CanalDeAvisos.ID);
        PluginCall estado = llamada();
        PluginCall pide = llamada();

        plugin.estado(estado);
        plugin.pide(pide);

        assertEquals("denegado", resuelto(estado).getString("permiso"));
        assertEquals("denegado", resuelto(pide).getString("permiso"));
        assertTrue(fuente.pedidas.isEmpty());
    }

    @Test
    public void sinElCanalCreadoTodaviaSigueConcedido() {
        concede();
        app().getSystemService(NotificationManager.class).deleteNotificationChannel(CanalDeAvisos.ID);
        PluginCall estado = llamada();

        plugin.estado(estado);

        assertEquals("concedido", resuelto(estado).getString("permiso"));
    }

    @Test
    public void conSoloElCanalDeLaAppAbiertaApagadoSigueConcedido() {
        concede();
        apagaElCanal(CanalDeAvisos.ID_APP_ABIERTA);
        PluginCall estado = llamada();

        plugin.estado(estado);

        assertEquals("concedido", resuelto(estado).getString("permiso"));
    }

    // P6

    private void contesta(boolean si) {
        ShadowActivity.PermissionsRequest pregunta = shadowOf(actividad).getLastRequestedPermission();
        if (si) {
            concede();
        } else {
            app().getSharedPreferences("PluginPermStates", Context.MODE_PRIVATE)
                .edit()
                .putString(Manifest.permission.POST_NOTIFICATIONS, PermissionState.DENIED.toString())
                .commit();
        }
        actividad.onRequestPermissionsResult(
            pregunta.requestCode,
            pregunta.requestedPermissions,
            new int[] { si ? PackageManager.PERMISSION_GRANTED : PackageManager.PERMISSION_DENIED }
        );
        ShadowLooper.idleMainLooper();
    }

    @Test
    public void aceptarLaPreguntaDaElToken() {
        PluginCall pide = llamada();
        when(pide.getCallbackId()).thenReturn("1");
        when(pide.getMethodName()).thenReturn("pide");
        when(pide.getPluginId()).thenReturn("AvisosDelMovil");
        plugin.pide(pide);

        contesta(true);
        assertEquals(1, fuente.pedidas.size());
        fuente.pedidas.get(0).token("t0k3n");

        JSObject respuesta = resuelto(pide);
        assertEquals("concedido", respuesta.getString("permiso"));
        assertEquals("t0k3n", respuesta.getString("token"));
    }

    @Test
    public void rechazarLaPreguntaEsDenegado() {
        PluginCall pide = llamada();
        when(pide.getCallbackId()).thenReturn("2");
        when(pide.getMethodName()).thenReturn("pide");
        when(pide.getPluginId()).thenReturn("AvisosDelMovil");
        plugin.pide(pide);

        contesta(false);

        assertEquals("denegado", resuelto(pide).getString("permiso"));
        assertTrue(fuente.pedidas.isEmpty());
    }

    // P7

    @Test
    public void sinTokenATiempoSeRechazaUnaVez() {
        concede();
        PluginCall pide = llamada();
        plugin.pide(pide);

        ShadowLooper.idleMainLooper(AvisosDelMovilPlugin.ESPERA_DEL_TOKEN_MS - 1, TimeUnit.MILLISECONDS);
        verify(pide, never()).reject(anyString(), anyString());
        ShadowLooper.idleMainLooper(1, TimeUnit.MILLISECONDS);
        verify(pide).reject(anyString(), eq("tiempo"));

        // A token after the wait is dropped
        fuente.pedidas.get(0).token("tarde");
        fuente.pedidas.get(0).fallo();
        verify(pide, never()).resolve(any());
        verify(pide).reject(anyString(), anyString());
    }

    @Test
    public void unFalloDeFirebaseSeRechazaYNoLlegaLaEspera() {
        concede();
        PluginCall pide = llamada();
        plugin.pide(pide);

        fuente.pedidas.get(0).fallo();
        fuente.pedidas.get(0).token("tarde");
        ShadowLooper.idleMainLooper(AvisosDelMovilPlugin.ESPERA_DEL_TOKEN_MS, TimeUnit.MILLISECONDS);

        verify(pide).reject(anyString(), eq("fallo"));
        verify(pide, never()).resolve(any());
    }

    @Test
    public void unTokenVacioOAusenteSeRechaza() {
        concede();
        for (String token : new String[] { "", null }) {
            PluginCall pide = llamada();
            plugin.pide(pide);

            fuente.pedidas.get(fuente.pedidas.size() - 1).token(token);
            ShadowLooper.idleMainLooper(AvisosDelMovilPlugin.ESPERA_DEL_TOKEN_MS, TimeUnit.MILLISECONDS);

            verify(pide).reject(anyString(), eq("fallo"));
            verify(pide, never()).resolve(any());
        }
    }

    @Test
    public void elTokenLlegaYLaEsperaYaNoRechaza() {
        concede();
        PluginCall pide = llamada();
        plugin.pide(pide);

        fuente.pedidas.get(0).token("t");
        fuente.pedidas.get(0).token("otro");
        ShadowLooper.idleMainLooper(AvisosDelMovilPlugin.ESPERA_DEL_TOKEN_MS, TimeUnit.MILLISECONDS);

        assertEquals("t", resuelto(pide).getString("token"));
        verify(pide, never()).reject(anyString(), anyString());
    }

    // P8, P9, P10

    private void avisoEnLaBandeja() {
        NotificationManager gestor = app().getSystemService(NotificationManager.class);
        gestor.notify(7, new Notification.Builder(app(), CanalDeAvisos.ID).setSmallIcon(R.drawable.ic_aviso).build());
        assertEquals(1, shadowOf(gestor).getAllNotifications().size());
    }

    private int enLaBandeja() {
        return shadowOf(app().getSystemService(NotificationManager.class)).getAllNotifications().size();
    }

    @Test
    public void ponerElNumeroACeroQuitaLosAvisos() {
        avisoEnLaBandeja();
        PluginCall call = conNumero(0);

        plugin.ponNumero(call);

        assertEquals(0, enLaBandeja());
        verify(call).resolve();
    }

    @Test
    public void otroNumeroNoQuitaNada() {
        avisoEnLaBandeja();
        for (int numero : new int[] { 1, 42, 99 }) {
            PluginCall call = conNumero(numero);

            plugin.ponNumero(call);

            verify(call).resolve();
        }
        assertEquals(1, enLaBandeja());
    }

    @Test
    public void unNumeroFueraDeRangoSeRechaza() {
        avisoEnLaBandeja();
        for (Integer numero : new Integer[] { -1, 100, null }) {
            PluginCall call = conNumero(numero);

            plugin.ponNumero(call);

            verify(call).reject(anyString());
            verify(call, never()).resolve();
        }
        assertEquals(1, enLaBandeja());
    }

    // P11

    @Test
    public void abreLosAjustesDeAvisosDeLaApp() {
        PluginCall call = llamada();

        plugin.abreAjustes(call);

        Intent abierto = shadowOf(actividad).getNextStartedActivity();
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, abierto.getAction());
        assertEquals("com.comebackgolf.app", abierto.getStringExtra(Settings.EXTRA_APP_PACKAGE));
        verify(call).resolve();
    }

    @Test
    public void enAndroid7EsLaPaginaDeLaApp() {
        int sdk = Build.VERSION.SDK_INT;
        ReflectionHelpers.setStaticField(Build.VERSION.class, "SDK_INT", Build.VERSION_CODES.N_MR1);
        try {
            Intent ajustes = AvisosDelMovilPlugin.ajustes("com.comebackgolf.app");
            assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, ajustes.getAction());
            assertEquals("package:com.comebackgolf.app", ajustes.getDataString());
            ReflectionHelpers.setStaticField(Build.VERSION.class, "SDK_INT", Build.VERSION_CODES.O);
            assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, AvisosDelMovilPlugin.ajustes("com.comebackgolf.app").getAction());
        } finally {
            ReflectionHelpers.setStaticField(Build.VERSION.class, "SDK_INT", sdk);
        }
    }

    @Test
    public void sinAjustesDeAvisosAbreLaPaginaDeLaApp() {
        shadowOf(app()).checkActivities(true);
        ResolveInfo pagina = new ResolveInfo();
        pagina.activityInfo = new android.content.pm.ActivityInfo();
        pagina.activityInfo.packageName = "com.android.settings";
        pagina.activityInfo.name = "AppInfo";
        shadowOf(app().getPackageManager()).addResolveInfoForIntent(AvisosDelMovilPlugin.ajustesDeLaApp("com.comebackgolf.app"), pagina);
        PluginCall call = llamada();

        plugin.abreAjustes(call);

        Intent abierto = shadowOf(actividad).getNextStartedActivity();
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, abierto.getAction());
        verify(call).resolve();
    }

    @Test
    public void sinNingunosAjustesSeRechaza() {
        shadowOf(app()).checkActivities(true);
        PluginCall call = llamada();

        plugin.abreAjustes(call);

        verify(call).reject(anyString());
        verify(call, never()).resolve();
    }

    // P12, P13

    private static PluginCall oyente() {
        PluginCall call = mock(PluginCall.class);
        when(call.getString("eventName")).thenReturn("avisoTocado");
        return call;
    }

    private void escucha(PluginCall oyente) {
        // As a call from the page: on the plugin thread
        HiloDeLosPlugins.enElHilo(actividad.getBridge(), () -> plugin.addListener(oyente));
    }

    @Test
    public void unToqueSeGuardaHastaQueLaWebEscucha() {
        plugin.tocado("/competitions/42");
        HiloDeLosPlugins.drena(actividad.getBridge());
        PluginCall oyente = oyente();

        escucha(oyente);

        assertEquals("/competitions/42", resuelto(oyente).getString("ruta"));
    }

    @Test
    public void conLaWebEscuchandoLlegaEnElMomento() {
        PluginCall oyente = oyente();
        escucha(oyente);

        plugin.tocado("/");
        HiloDeLosPlugins.drena(actividad.getBridge());

        assertEquals("/", resuelto(oyente).getString("ruta"));
    }

    @Test
    public void elToqueVaPorElHiloDeLosPlugins() {
        // Delivered on the plugin thread, after what is queued there (an addListener),
        // never from the UI thread at the same time
        PluginCall oyente = oyente();
        escucha(oyente);
        CountDownLatch suelta = HiloDeLosPlugins.detiene(actividad.getBridge());

        plugin.tocado("/matches/1");
        verify(oyente, never()).resolve(any());

        suelta.countDown();
        HiloDeLosPlugins.drena(actividad.getBridge());
        assertEquals("/matches/1", resuelto(oyente).getString("ruta"));
    }

    @Test
    public void unaRutaQueNoEsDelSitioNoSeAvisa() {
        for (String ruta : new String[] { null, "", "competitions", "https://evil.example/" }) {
            plugin.tocado(ruta);
        }
        HiloDeLosPlugins.drena(actividad.getBridge());
        PluginCall oyente = oyente();

        escucha(oyente);

        verify(oyente, never()).resolve(any());
    }

    // P14

    @Test
    public void elCanalDeAvisosExisteDesdeElArranque() {
        NotificationChannel canal = app().getSystemService(NotificationManager.class).getNotificationChannel("avisos");
        assertNotNull(canal);
        assertEquals("Comeback Golf notifications", canal.getName().toString());
        // Heads-up banner and sound, like iOS (owner, 6 Dec 2026)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, canal.getImportance());
        assertNotNull(canal.getSound());
        NotificationChannel abierta = app().getSystemService(NotificationManager.class).getNotificationChannel("avisos_app_abierta");
        assertEquals("Comeback Golf notifications with the app open", abierta.getName().toString());
        assertEquals(NotificationManager.IMPORTANCE_HIGH, abierta.getImportance());
        assertNull(abierta.getSound());
        assertFalse(abierta.shouldVibrate());
    }

    @Test
    @Config(qualifiers = "es")
    public void losCanalesEnElIdiomaDelMovil() {
        NotificationManager gestor = app().getSystemService(NotificationManager.class);
        assertEquals("Avisos de Comeback Golf", gestor.getNotificationChannel("avisos").getName().toString());
        assertEquals("Avisos con la app abierta", gestor.getNotificationChannel("avisos_app_abierta").getName().toString());
    }

    @Test
    @Config(qualifiers = "ca")
    public void sinSuIdiomaLosCanalesSalenEnCastellano() {
        // Spain first: Catalan, Galician or Basque fall back to Spanish, not to English
        NotificationManager gestor = app().getSystemService(NotificationManager.class);
        assertEquals("Avisos de Comeback Golf", gestor.getNotificationChannel("avisos").getName().toString());
        assertEquals("Avisos con la app abierta", gestor.getNotificationChannel("avisos_app_abierta").getName().toString());
    }

    @Test
    public void laActividadRegistraElPlugin() {
        assertTrue(actividad.getBridge().getPlugin("AvisosDelMovil").getInstance() instanceof AvisosDelMovilPlugin);
    }

    // The Firebase source itself

    @Test
    public void firebaseEstaConfiguradaSoloConSuApp() {
        TokenDeFirebase firebase = new TokenDeFirebase();
        assertFalse(firebase.configurada(app()));
        FirebaseApp.initializeApp(
            app(),
            new FirebaseOptions.Builder().setApplicationId("1:1234567890:android:abc").setProjectId("prueba").setApiKey("clave").build()
        );
        try {
            assertTrue(firebase.configurada(app()));
        } finally {
            FirebaseApp.getInstance().delete();
        }
    }

    @Test
    public void sinFirebaseElTokenFallaSinRomperNada() {
        boolean[] fallo = new boolean[1];
        new TokenDeFirebase().pide(
            new FuenteDelToken.Respuesta() {
                @Override
                public void token(String token) {
                    throw new AssertionError("no token without Firebase");
                }

                @Override
                public void fallo() {
                    fallo[0] = true;
                }
            }
        );
        assertTrue(fallo[0]);
    }
}
