package com.comebackgolf.app;

import android.content.Intent;
import android.os.Bundle;
import android.webkit.CookieManager;
import android.webkit.WebView;
import androidx.activity.OnBackPressedCallback;
import com.getcapacitor.BridgeActivity;
import java.util.Objects;

public class MainActivity extends BridgeActivity {

    // Android recreating the activity after killing the app hands it the Intent it
    // was first started with. If that was a return from Google, its code is spent
    private boolean recreada;
    private boolean creando;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        // The bridge loads its core plugins first and then these, which replace the
        // core ones of the same name: from then on every call from JavaScript reaches
        // a blocking plugin (see each class for why)
        registerPlugin(BlockedHttpPlugin.class);
        registerPlugin(BlockedCookiesPlugin.class);
        registerPlugin(BlockedWebViewPlugin.class);
        // Not a replacement: how Google's sign-in page opens (see the class)
        registerPlugin(GoogleEnPestanaPlugin.class);
        recreada = savedInstanceState != null;
        creando = true;
        super.onCreate(savedInstanceState);
        creando = false;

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
     * The only thing the app reads from an Intent: the return from Google's sign-in,
     * which arrives through the App Link of the manifest (see VueltaDeGoogle). The
     * bridge also calls this while the activity is created, with the Intent that
     * started it: that is how the return gets in when the app was not running.
     */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (bridge == null || (creando && recreada)) {
            return;
        }
        String vuelta = VueltaDeGoogle.de(intent, bridge.getServerUrl());
        if (vuelta != null) {
            bridge.getWebView().loadUrl(vuelta);
        }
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
