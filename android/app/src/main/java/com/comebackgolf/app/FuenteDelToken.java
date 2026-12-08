package com.comebackgolf.app;

import android.content.Context;

/**
 * Where the device's push token comes from: Firebase Cloud Messaging in the app
 * (TokenDeFirebase), a fake in the tests.
 */
interface FuenteDelToken {
    /** The answer, once: a token or a failure. */
    interface Respuesta {
        void token(String token);

        void fallo();
    }

    /** Whether the app was built with a Firebase configuration (google-services.json). */
    boolean configurada(Context contexto);

    void pide(Respuesta respuesta);
}
