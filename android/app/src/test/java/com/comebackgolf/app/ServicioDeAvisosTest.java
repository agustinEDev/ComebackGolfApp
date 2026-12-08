package com.comebackgolf.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.os.Bundle;
import com.google.firebase.messaging.RemoteMessage;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowPendingIntent;

/**
 * What Firebase hands the app (API ADR-063): the notifications that arrive with the app
 * open, and the silent badge message.
 *
 *   case | message                                      | result
 *   -----|----------------------------------------------|----------------------------------
 *   S1   | notification (body, count, data.route)       | shown on «avisos_app_abierta» (banner,
 *        |                                              | no sound), with its
 *        |                                              | number; tapping opens the app with
 *        |                                              | the route
 *   S2   | data only (data.badge)                       | nothing shown; with "0" the app's
 *        |                                              | notifications leave the tray
 *   S3   | notification with a route not starting /     | shown, the tap carries no route
 *   S4   | notification, permission not granted         | nothing shown
 *   S5   | a new token                                  | nothing kept, nothing shown
 *   S6   | (the service starts)                         | the channel exists
 */
@RunWith(RobolectricTestRunner.class)
public class ServicioDeAvisosTest {

    private ServicioDeAvisos servicio;

    @Before
    public void arranca() {
        servicio = Robolectric.buildService(ServicioDeAvisos.class).create().get();
        shadowOf(app()).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
    }

    private static Application app() {
        return RuntimeEnvironment.getApplication();
    }

    /** A message as FCM delivers it: the notification keys, then the data ones. */
    private static RemoteMessage mensaje(String cuerpo, String numero, String ruta, String badge) {
        Bundle datos = new Bundle();
        if (cuerpo != null) {
            datos.putString("gcm.n.e", "1");
            datos.putString("gcm.notification.body", cuerpo);
        }
        if (numero != null) {
            datos.putString("gcm.notification.notification_count", numero);
        }
        if (ruta != null) {
            datos.putString("route", ruta);
        }
        if (badge != null) {
            datos.putString("badge", badge);
        }
        datos.putString("google.message_id", "0:1");
        return new RemoteMessage(datos);
    }

    private static List<Notification> enLaBandeja() {
        return shadowOf(app().getSystemService(NotificationManager.class)).getAllNotifications();
    }

    @Test
    public void conLaAppAbiertaSeMuestraSinSonidoYConSuRuta() {
        servicio.onMessageReceived(mensaje("Te toca anotar el hoyo 3", "4", "/matches/9", "4"));

        List<Notification> avisos = enLaBandeja();
        assertEquals(1, avisos.size());
        Notification aviso = avisos.get(0);
        // Its own channel: a heads-up banner without sound (setSilent would drop the banner)
        assertEquals("avisos_app_abierta", aviso.getChannelId());
        assertEquals("Te toca anotar el hoyo 3", aviso.extras.getString(Notification.EXTRA_TEXT));
        assertEquals("Comeback Golf", aviso.extras.getString(Notification.EXTRA_TITLE));
        assertEquals(4, aviso.number);
        assertEquals(R.drawable.ic_aviso, aviso.getSmallIcon().getResId());
        assertEquals(app().getColor(R.color.color_de_los_avisos), aviso.color);
        // It alerts (the banner): the quiet comes from its channel, not from the notification
        assertEquals(Notification.GROUP_ALERT_ALL, aviso.getGroupAlertBehavior());
        NotificationChannel canal = app().getSystemService(NotificationManager.class).getNotificationChannel("avisos_app_abierta");
        assertEquals(NotificationManager.IMPORTANCE_HIGH, canal.getImportance());
        assertNull(canal.getSound());
        assertFalse(canal.shouldVibrate());
        assertTrue((aviso.flags & Notification.FLAG_AUTO_CANCEL) != 0);

        ShadowPendingIntent alTocar = shadowOf(aviso.contentIntent);
        assertTrue(alTocar.isActivityIntent());
        assertTrue(alTocar.isImmutable());
        Intent abre = alTocar.getSavedIntent();
        assertEquals(MainActivity.class.getName(), abre.getComponent().getClassName());
        assertEquals("/matches/9", AvisoTocado.de(abre));
    }

    private static void avisoEnLaBandeja(int id) {
        NotificationManager gestor = app().getSystemService(NotificationManager.class);
        gestor.notify(id, new Notification.Builder(app(), CanalDeAvisos.ID).setSmallIcon(R.drawable.ic_aviso).build());
    }

    @Test
    public void elMensajeSilenciosoDelNumeroNoMuestraNada() {
        servicio.onMessageReceived(mensaje(null, null, null, "3"));

        assertTrue(enLaBandeja().isEmpty());
    }

    @Test
    public void unNumeroDistintoDeCeroNoQuitaLosAvisos() {
        avisoEnLaBandeja(1);
        avisoEnLaBandeja(2);
        for (String badge : new String[] { "3", "1", "00", " 0", "", null }) {
            servicio.onMessageReceived(mensaje(null, null, null, badge));
        }

        assertEquals(2, enLaBandeja().size());
    }

    @Test
    public void elNumeroACeroQuitaLosAvisosDeLaBandeja() {
        avisoEnLaBandeja(1);
        avisoEnLaBandeja(2);

        servicio.onMessageReceived(mensaje(null, null, null, "0"));

        assertTrue(enLaBandeja().isEmpty());
    }

    @Test
    public void unAvisoConNumeroCeroNoQuitaLaBandeja() {
        // Only the silent message clears: a visible notification is shown as it comes
        avisoEnLaBandeja(1);

        servicio.onMessageReceived(mensaje("Hola", "0", "/", "0"));

        assertEquals(2, enLaBandeja().size());
    }

    @Test
    public void unaRutaQueNoEsDelSitioNoViajaEnElToque() {
        servicio.onMessageReceived(mensaje("Hola", null, "https://evil.example/", null));

        Notification aviso = enLaBandeja().get(0);
        Intent abre = shadowOf(aviso.contentIntent).getSavedIntent();
        assertFalse(abre.hasExtra(AvisoTocado.RUTA));
        assertEquals(0, aviso.number);
    }

    @Test
    public void sinPermisoNoSeMuestraNada() {
        shadowOf(app()).denyPermissions(Manifest.permission.POST_NOTIFICATIONS);

        servicio.onMessageReceived(mensaje("Hola", "1", "/", null));

        assertTrue(enLaBandeja().isEmpty());
    }

    @Test
    public void conLosAvisosApagadosNoSeMuestraNada() {
        shadowOf(app().getSystemService(NotificationManager.class)).setNotificationsEnabled(false);

        servicio.onMessageReceived(mensaje("Hola", "1", "/", null));

        assertTrue(enLaBandeja().isEmpty());
    }

    @Test
    public void conElCanalDeLaAppAbiertaApagadoNoSeMuestraNada() {
        AvisosDelMovilPluginTest.apagaElCanal(CanalDeAvisos.ID_APP_ABIERTA);

        servicio.onMessageReceived(mensaje("Hola", "1", "/", null));

        assertTrue(enLaBandeja().isEmpty());
    }

    @Test
    public void unCanalQueAunNoExisteCuentaComoEncendido() {
        // Not created yet: it will be, high, when the plugin or this service starts
        app().getSystemService(NotificationManager.class).deleteNotificationChannel(CanalDeAvisos.ID_APP_ABIERTA);

        assertTrue(CanalDeAvisos.puedeAvisar(app(), CanalDeAvisos.ID_APP_ABIERTA));
    }

    @Test
    public void enLaPantallaBloqueadaSoloSeVeQueHayUnAviso() {
        servicio.onMessageReceived(mensaje("Te toca anotar el hoyo 3", "1", "/", null));

        Notification aviso = enLaBandeja().get(0);
        assertEquals(Notification.VISIBILITY_PRIVATE, aviso.visibility);
        assertNotNull(aviso.publicVersion);
        assertEquals("You have a new notification", aviso.publicVersion.extras.getString(Notification.EXTRA_TEXT));
        assertEquals("Comeback Golf", aviso.publicVersion.extras.getString(Notification.EXTRA_TITLE));
    }

    @Test
    @org.robolectric.annotation.Config(qualifiers = "es")
    public void enLaPantallaBloqueadaEnCastellano() {
        servicio.onMessageReceived(mensaje("Te toca anotar el hoyo 3", "1", "/", null));

        Notification aviso = enLaBandeja().get(0);
        assertEquals("Tienes un aviso nuevo", aviso.publicVersion.extras.getString(Notification.EXTRA_TEXT));
    }

    @Test
    public void conSoloElOtroCanalApagadoSeMuestra() {
        AvisosDelMovilPluginTest.apagaElCanal(CanalDeAvisos.ID);

        servicio.onMessageReceived(mensaje("Hola", "1", "/", null));

        assertEquals(1, enLaBandeja().size());
    }

    @Test
    public void sinCuerpoNoSeMuestraNada() {
        Bundle datos = new Bundle();
        datos.putString("gcm.n.e", "1");
        datos.putString("gcm.notification.title", "Solo un titulo");

        servicio.onMessageReceived(new RemoteMessage(datos));

        assertTrue(enLaBandeja().isEmpty());
    }

    @Test
    public void unTokenNuevoNoDejaNada() {
        servicio.onNewToken("nuevo");

        assertTrue(enLaBandeja().isEmpty());
    }

    @Test
    public void elCanalExisteEnCuantoArrancaElServicio() {
        assertNotNull(app().getSystemService(NotificationManager.class).getNotificationChannel(CanalDeAvisos.ID));
        assertNotNull(app().getSystemService(NotificationManager.class).getNotificationChannel(CanalDeAvisos.ID_APP_ABIERTA));
    }
}
