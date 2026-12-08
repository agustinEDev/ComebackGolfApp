package com.comebackgolf.app;

import android.content.Context;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.FirebaseMessaging;

/**
 * The FCM token. Firebase only starts when the build had a google-services.json
 * (android/app/build.gradle applies its plugin only then): without one there is no
 * FirebaseApp, the app has no push, and the plugin answers «denegado».
 *
 * The token never leaves this class but to the web app, and is never logged.
 */
final class TokenDeFirebase implements FuenteDelToken {

    @Override
    public boolean configurada(Context contexto) {
        return !FirebaseApp.getApps(contexto).isEmpty();
    }

    @Override
    public void pide(Respuesta respuesta) {
        try {
            FirebaseMessaging.getInstance()
                .getToken()
                .addOnCompleteListener(tarea -> {
                    if (tarea.isSuccessful()) {
                        respuesta.token(tarea.getResult());
                    } else {
                        respuesta.fallo();
                    }
                });
        } catch (RuntimeException sinFirebase) {
            // No FirebaseApp (or one Firebase cannot use): no token, never a crash
            respuesta.fallo();
        }
    }
}
