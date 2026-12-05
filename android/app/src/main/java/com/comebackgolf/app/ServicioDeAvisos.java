package com.comebackgolf.app;

import androidx.core.app.NotificationManagerCompat;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

/**
 * What Firebase hands the app (API ADR-063). Not exported: only Firebase, inside the
 * app, starts it.
 *
 * - A notification with the app in the background or closed never gets here: Firebase
 *   shows it by itself, on the app's channel (CanalDeAvisos), with its number.
 * - A notification with the app open gets here, and is shown without sound.
 * - The silent badge message (data only, `data.badge`): Android has no icon number
 *   apart from the notifications waiting, so a number of "0" (nothing pending, also when
 *   it was seen on another device) removes the app's notifications from the tray, as
 *   `ponNumero(0)` does. Any other number does nothing.
 */
public class ServicioDeAvisos extends FirebaseMessagingService {

    /** The icon number of the API's silent message, a string (API PUSH_NOTIFICATIONS.md). */
    static final String NUMERO = "badge";
    static final String NUMERO_CERO = "0";

    @Override
    public void onCreate() {
        super.onCreate();
        // Firebase shows the background notifications on it: it must exist
        CanalDeAvisos.crea(this);
    }

    @Override
    public void onMessageReceived(RemoteMessage mensaje) {
        RemoteMessage.Notification aviso = mensaje.getNotification();
        if (aviso == null) {
            if (NUMERO_CERO.equals(mensaje.getData().get(NUMERO))) {
                NotificationManagerCompat.from(this).cancelAll();
            }
            return;
        }
        CanalDeAvisos.muestraEnSilencio(this, aviso.getBody(), aviso.getNotificationCount(), mensaje.getData().get(AvisoTocado.RUTA));
    }

    /**
     * Nothing to keep: the web app asks for the token (`pide`) every time it opens with
     * the permission granted, and sends it to the API then.
     */
    @Override
    public void onNewToken(String token) {
        // Deliberately empty: the token is neither stored nor logged here
    }
}
