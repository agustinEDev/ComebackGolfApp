package com.comebackgolf.app;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

/**
 * What Firebase hands the app (API ADR-063). Not exported: only Firebase, inside the
 * app, starts it.
 *
 * - A notification with the app in the background or closed never gets here: Firebase
 *   shows it by itself, on the app's channel (CanalDeAvisos), with its number.
 * - A notification with the app open gets here, and is shown without sound.
 * - The silent badge message (data only, `data.badge`) has nothing to do: Android has
 *   no icon number apart from the notifications waiting.
 */
public class ServicioDeAvisos extends FirebaseMessagingService {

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
