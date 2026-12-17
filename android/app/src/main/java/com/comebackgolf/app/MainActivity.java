package com.comebackgolf.app;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.CookieManager;
import android.webkit.WebView;
import androidx.activity.OnBackPressedCallback;
import com.getcapacitor.BridgeActivity;
import com.getcapacitor.PluginHandle;
import java.util.Objects;

public class MainActivity extends BridgeActivity {

    /** The activity was recreated: the Intent it is handed again is the one already followed */
    private boolean recreada;
    /** While the bridge is created: it passes the starting Intent to onNewIntent */
    private boolean creando;
    /**
     * The route of the last link handed to the web app, kept in the saved state while the
     * web app has not listened yet: Capacitor keeps it in the plugin, which a recreation
     * replaces. Handed over again once after a recreation, never once it was taken
     */
    private String enlacePendiente;
    private static final String ENLACE_PENDIENTE = "enlacePendiente";

    @Override
    public void onCreate(Bundle savedInstanceState) {
        // The bridge loads its core plugins first and then these, which replace the
        // core ones of the same name: from then on every call from JavaScript reaches
        // a blocking plugin (see each class for why)
        registerPlugin(BlockedHttpPlugin.class);
        registerPlugin(BlockedCookiesPlugin.class);
        registerPlugin(BlockedWebViewPlugin.class);
        // Not replacements: how Google's and Apple's sign-in pages open (see the classes)
        registerPlugin(GoogleEnPestanaPlugin.class);
        registerPlugin(AppleEnPestanaPlugin.class);
        registerPlugin(BarrasDelSistemaPlugin.class);
        // Push notifications and the icon number (web ADR-018)
        registerPlugin(AvisosDelMovilPlugin.class);
        // The system share sheet with the image of a share (web ADR-020)
        registerPlugin(CompartirDelMovilPlugin.class);
        // A tapped notification that opened the app carries its route as an extra:
        // read before the extras are dropped. Not when the activity is recreated, whose
        // Intent is the one already handled
        String tocado = savedInstanceState == null ? AvisoTocado.de(getIntent()) : null;
        // Capacitor takes settings of its own from the extras of the Intent that
        // starts the activity, and a web page can now send one (the App Link is
        // BROWSABLE). The app uses none
        getIntent().replaceExtras((Bundle) null);
        recreada = savedInstanceState != null;
        creando = true;
        super.onCreate(savedInstanceState);
        creando = false;
        // A link the web app had not taken before the recreation: once more, to the new
        // plugin. Checked again, as any route the plugin takes
        if (bridge != null && recreada) {
            String guardado = savedInstanceState.getString(ENLACE_PENDIENTE);
            if (AvisoTocado.esRuta(guardado)) {
                enlacePendiente = guardado;
                avisaDelToque(guardado);
            }
        }

        // Without a working system WebView, Capacitor shows its «no WebView» screen and
        // creates no bridge: there is nothing to harden, and that screen must stay
        if (bridge == null) {
            return;
        }

        // The core plugins were loaded all the same, and two of them added JavaScript
        // interfaces of their own, outside the plugin calls: the cookies one writes
        // cookies for any domain. Removed before the first page loads
        WebView webView = bridge.getWebView();
        webView.removeJavascriptInterface("CapacitorCookiesAndroidInterface");
        webView.removeJavascriptInterface("CapacitorHttpAndroidInterface");
        // Until the page paints, the WebView shows its own background: the brand one of
        // the system theme, like the strips around it. capacitor.config.json can only give
        // one colour, the light one, and in dark mode it flashed between two dark strips
        webView.setBackgroundColor(getColor(R.color.fondo_de_la_ventana));
        // Kept by the plugin until the web app listens
        avisaDelToque(tocado);

        // Back goes back in the web app, as in a browser; on its first screen, and on
        // the error page, it leaves the app, as Android expects. Going back from the
        // error page would retry the load that failed and show the page again
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                boolean enLaPaginaDeError = Objects.equals(bridge.getErrorUrl(), webView.getUrl());
                if (webView.canGoBack() && !enLaPaginaDeError) {
                    webView.goBack();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                    setEnabled(true);
                }
            }
        });
    }

    /**
     * What the app takes from an Intent: the return from Google's or Apple's sign-in,
     * which arrives through an App Link of the manifest (see VueltaDeGoogle and
     * VueltaDeApple), the route of a tapped notification (see AvisoTocado), and the page
     * of a share or an invite link, another App Link (see EnlaceDeLaWeb). The
     * bridge also calls this while the activity is created, with
     * the Intent that started it: that is how the return gets in when the app was not
     * running.
     *
     * Only the return of the sign-in the app is waiting for (see SalidaAGoogle and
     * SalidaAApple, which keep its `state`), and only once: any app and any link can
     * send this Intent, and loading it replaces the screen the user is on. An Intent
     * replayed by Android from the recent apps is an old return, whose code is spent.
     */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (bridge == null) {
            return;
        }
        if ((intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) {
            return;
        }
        String tocado = AvisoTocado.de(intent);
        if (tocado != null) {
            avisaDelToque(tocado);
            return;
        }
        // A share or an invite link (app 1.3, web ADR-020): its page, through the same
        // event as a tapped notification. Not again when the activity is recreated
        String enlace = EnlaceDeLaWeb.de(intent, bridge.getServerUrl());
        if (enlace != null) {
            if (!(creando && recreada)) {
                avisaDelToque(enlace);
                enlacePendiente = enlace;
            }
            return;
        }
        String vuelta = VueltaDeGoogle.de(intent, bridge.getServerUrl());
        if (vuelta != null && SalidaAGoogle.gasta(this, Uri.parse(vuelta).getQueryParameter("state"))) {
            bridge.getWebView().loadUrl(vuelta);
            return;
        }
        String deApple = VueltaDeApple.de(intent, bridge.getServerUrl());
        if (deApple != null && SalidaAApple.dejaPasar(this, Uri.parse(deApple).getQueryParameter("state"))) {
            bridge.getWebView().loadUrl(deApple);
        }
    }

    /**
     * Only a link the web app has not taken yet survives a recreation: once the web app
     * listens, Capacitor has handed over everything it kept
     */
    @Override
    public void onSaveInstanceState(Bundle estado) {
        super.onSaveInstanceState(estado);
        if (enlacePendiente == null || bridge == null) {
            return;
        }
        PluginHandle avisos = bridge.getPlugin("AvisosDelMovil");
        if (avisos == null || ((AvisosDelMovilPlugin) avisos.getInstance()).escuchaLaWeb()) {
            enlacePendiente = null;
            return;
        }
        estado.putString(ENLACE_PENDIENTE, enlacePendiente);
    }

    /** The route of a tapped notification, to the plugin that tells the web app. */
    private void avisaDelToque(String ruta) {
        if (ruta == null) {
            return;
        }
        PluginHandle avisos = bridge.getPlugin("AvisosDelMovil");
        if (avisos == null) {
            return;
        }
        ((AvisosDelMovilPlugin) avisos.getInstance()).tocado(ruta);
    }

    /**
     * The WebView only writes its cookies to disk every so often. The session
     * cookie set by the API at sign-in could be lost if the system killed the
     * app before that happened, so it is written as soon as the app leaves the
     * foreground, off the main thread because it is disk I/O.
     */
    @Override
    public void onPause() {
        super.onPause();
        new Thread(() -> CookieManager.getInstance().flush()).start();
    }
}
