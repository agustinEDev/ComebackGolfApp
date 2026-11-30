package com.comebackgolf.app;

import android.webkit.CookieManager;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

    /**
     * The WebView only writes its cookies to disk every so often. The session
     * cookie set by the API at sign-in could be lost if the system killed the
     * app before that happened, so it is written as soon as the app leaves the
     * foreground.
     */
    @Override
    public void onPause() {
        super.onPause();
        CookieManager.getInstance().flush();
    }
}
