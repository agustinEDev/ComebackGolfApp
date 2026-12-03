package com.comebackgolf.app;

import static org.robolectric.Shadows.shadowOf;

import android.content.pm.ActivityInfo;
import android.content.pm.ResolveInfo;
import org.robolectric.RuntimeEnvironment;

/** What Android answers, in the tests, when asked for the default browser */
final class NavegadorPorDefecto {

    private NavegadorPorDefecto() {}

    /** That app's activity answers every https page by default */
    static void es(String paquete, String actividad) {
        ResolveInfo navegador = new ResolveInfo();
        navegador.activityInfo = new ActivityInfo();
        navegador.activityInfo.packageName = paquete;
        navegador.activityInfo.name = actividad;
        shadowOf(RuntimeEnvironment.getApplication().getPackageManager())
            .addResolveInfoForIntent(PestanaDelNavegador.cualquierWeb(), navegador);
    }

    static void es(String paquete) {
        es(paquete, paquete + ".Main");
    }
}
