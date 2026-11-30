package com.comebackgolf.app;

import android.os.Bundle;
import android.webkit.CookieManager;
import android.webkit.WebView;
import androidx.activity.OnBackPressedCallback;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

    @Override
    public void onCreate(Bundle savedInstanceState) {
        // Registered before the bridge starts, they replace the core plugins of the
        // same name (see each class for why)
        registerPlugin(BlockedHttpPlugin.class);
        registerPlugin(BlockedCookiesPlugin.class);
        super.onCreate(savedInstanceState);

        // The core cookies plugin also exposes a JavaScript interface of its own,
        // outside the plugin calls, that writes cookies for any domain
        bridge.getWebView().removeJavascriptInterface("CapacitorCookiesAndroidInterface");

        // Back goes back in the web app, as in a browser; on its first screen it
        // leaves the app, as Android expects
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                WebView webView = bridge.getWebView();
                if (webView.canGoBack()) {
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
