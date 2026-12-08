package com.comebackgolf.app;

import android.Manifest;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.core.app.NotificationChannelCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import java.util.Arrays;

/**
 * The app's notification channels and the notification the app shows itself when one
 * arrives with the app open.
 *
 * - `avisos` («Avisos de Comeback Golf»): with the app in the background (or closed)
 *   Firebase shows the API's notification by itself on it (the manifest names it as
 *   Firebase's default), with its number: a heads-up banner with sound, as on iOS.
 * - `avisos_app_abierta` («Avisos con la app abierta»): with the app open Firebase hands
 *   the notification to ServicioDeAvisos, which shows it here. Same banner, no sound and
 *   no vibration, as iOS does with the app open. A channel of its own: a notification
 *   marked silent would not show its banner.
 *
 * Both high importance. Android keeps the importance and the sound a channel was created
 * with: changing either after a release needs a new id. Their names follow the language
 * of the phone, renamed on every launch.
 */
final class CanalDeAvisos {

    /** Never change: a new id is a second channel, with its own settings. */
    static final String ID = "avisos";
    static final String ID_APP_ABIERTA = "avisos_app_abierta";

    private CanalDeAvisos() {}

    /** Creates both channels, or renames them. Idempotent; nothing before Android 8. */
    static void crea(Context contexto) {
        NotificationManagerCompat.from(contexto).createNotificationChannelsCompat(
            Arrays.asList(
                new NotificationChannelCompat.Builder(ID, NotificationManagerCompat.IMPORTANCE_HIGH)
                    .setName(contexto.getString(R.string.canal_de_avisos))
                    .build(),
                new NotificationChannelCompat.Builder(ID_APP_ABIERTA, NotificationManagerCompat.IMPORTANCE_HIGH)
                    .setName(contexto.getString(R.string.canal_de_avisos_con_la_app_abierta))
                    .setSound(null, null)
                    .setVibrationEnabled(false)
                    .build()
            )
        );
    }

    /**
     * Whether the app may show notifications on a channel: Android 13 asks for the
     * permission; before, notifications are on unless switched off in the settings, for
     * the whole app or (Android 8+) for that channel. A channel not created yet counts as
     * on: it is created with high importance.
     */
    static boolean puedeAvisar(Context contexto, String canal) {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(contexto, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false;
        }
        NotificationManagerCompat avisos = NotificationManagerCompat.from(contexto);
        if (!avisos.areNotificationsEnabled()) {
            return false;
        }
        // Null before Android 8, where there are no channels
        NotificationChannelCompat suyo = avisos.getNotificationChannelCompat(canal);
        return suyo == null || suyo.getImportance() != NotificationManagerCompat.IMPORTANCE_NONE;
    }

    /**
     * Removes every notification of the app from the tray: the launchers drop their dot or
     * number. Android has no icon number of its own.
     */
    static void vacia(Context contexto) {
        NotificationManagerCompat.from(contexto).cancelAll();
    }

    /** What the lock screen shows of a notification: the app and a generic text. */
    private static android.app.Notification versionPublica(Context contexto) {
        return new NotificationCompat.Builder(contexto, ID_APP_ABIERTA)
            .setSmallIcon(R.drawable.ic_aviso)
            .setColor(contexto.getColor(R.color.color_de_los_avisos))
            .setContentTitle(contexto.getString(R.string.app_name))
            .setContentText(contexto.getString(R.string.aviso_en_la_pantalla_bloqueada))
            .build();
    }

    /**
     * A notification that arrived with the app open: a banner without sound or vibration.
     * On Android 7 (no channels) a notification only peeks with sound or vibration, so
     * there it only shows its icon in the status bar.
     * Tapping it opens its route, as a tap on one shown by the system does.
     */
    static void muestraConLaAppAbierta(Context contexto, String cuerpo, Integer numero, String ruta) {
        // The channel exists: the plugin and this service create it when they start
        if (cuerpo == null || !puedeAvisar(contexto, ID_APP_ABIERTA)) {
            return;
        }
        int id = (int) (System.nanoTime() & 0x7fffffff);
        Intent abre = new Intent(contexto, MainActivity.class);
        if (AvisoTocado.esRuta(ruta)) {
            abre.putExtra(AvisoTocado.RUTA, ruta);
        }
        PendingIntent alTocar = PendingIntent.getActivity(
            contexto,
            id,
            abre,
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT
        );
        NotificationCompat.Builder aviso = new NotificationCompat.Builder(contexto, ID_APP_ABIERTA)
            .setSmallIcon(R.drawable.ic_aviso)
            .setColor(contexto.getColor(R.color.color_de_los_avisos))
            // No title in the API's message: the app's name, as Firebase writes it
            .setContentTitle(contexto.getString(R.string.app_name))
            .setContentText(cuerpo)
            .setStyle(new NotificationCompat.BigTextStyle().bigText(cuerpo))
            .setContentIntent(alTocar)
            .setAutoCancel(true)
            // On the lock screen, only that there is a notification: the body stays hidden
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(versionPublica(contexto))
            // Before Android 8 there are no channels: the notification itself stays quiet
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setSound(null)
            .setVibrate(null);
        if (numero != null) {
            aviso.setNumber(numero);
        }
        try {
            NotificationManagerCompat.from(contexto).notify(id, aviso.build());
        } catch (SecurityException sinPermiso) {
            // Withdrawn between the check and the notification: nothing is shown
        }
    }
}
