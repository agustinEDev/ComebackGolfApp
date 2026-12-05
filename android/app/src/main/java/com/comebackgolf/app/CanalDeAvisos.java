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

/**
 * The app's one notification channel, «Avisos de Comeback Golf», and the notification
 * the app shows itself when one arrives with the app open.
 *
 * With the app in the background (or closed) Firebase shows the API's notification by
 * itself, on this channel (the manifest names it as Firebase's default), with its
 * number and its sound. With the app open Firebase hands it to ServicioDeAvisos, which
 * shows it here on the same channel but silent: the person is already in the app, as
 * on iOS (banner, no sound).
 */
final class CanalDeAvisos {

    /** Never changes: a new id would be a second channel, with its own settings. */
    static final String ID = "avisos";

    private CanalDeAvisos() {}

    /**
     * Creates the channel, or renames it in the language of the phone. Idempotent.
     * High importance: a heads-up banner with sound, as on iOS (owner, 6 Dec 2026). Android
     * keeps the importance a channel was created with, so changing it later would need a
     * new id: this one was never released with another importance.
     */
    static void crea(Context contexto) {
        // Before Android 8 there are no channels: the compat library does nothing there
        NotificationManagerCompat.from(contexto).createNotificationChannel(
            new NotificationChannelCompat.Builder(ID, NotificationManagerCompat.IMPORTANCE_HIGH)
                .setName(contexto.getString(R.string.canal_de_avisos))
                .build()
        );
    }

    /** Android 13 asks for the permission; before, notifications are on unless switched off. */
    static boolean puedeAvisar(Context contexto) {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(contexto, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false;
        }
        return NotificationManagerCompat.from(contexto).areNotificationsEnabled();
    }

    /**
     * A notification that arrived with the app open, shown without sound or vibration.
     * Tapping it opens its route, as a tap on one shown by the system does.
     */
    static void muestraEnSilencio(Context contexto, String cuerpo, Integer numero, String ruta) {
        if (cuerpo == null || !puedeAvisar(contexto)) {
            return;
        }
        crea(contexto);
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
        NotificationCompat.Builder aviso = new NotificationCompat.Builder(contexto, ID)
            .setSmallIcon(R.drawable.ic_aviso)
            .setColor(contexto.getColor(R.color.color_de_los_avisos))
            // No title in the API's message: the app's name, as Firebase writes it
            .setContentTitle(contexto.getString(R.string.app_name))
            .setContentText(cuerpo)
            .setStyle(new NotificationCompat.BigTextStyle().bigText(cuerpo))
            .setContentIntent(alTocar)
            .setAutoCancel(true)
            .setSilent(true);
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
