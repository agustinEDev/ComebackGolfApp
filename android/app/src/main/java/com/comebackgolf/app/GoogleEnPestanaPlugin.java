package com.comebackgolf.app;

import android.content.ActivityNotFoundException;
import android.net.Uri;
import androidx.browser.customtabs.CustomTabsIntent;
import com.getcapacitor.Plugin;
import com.getcapacitor.annotation.CapacitorPlugin;

/**
 * Opens Google's sign-in page in a Custom Tab: a browser tab on top of the app,
 * which closes by itself when the return comes back (web ADR-014).
 *
 * Google refuses to run inside a WebView, and Capacitor sends any other site to the
 * full browser, which leaves the user outside the app. This only decides how that
 * one page opens: it has no methods, so JavaScript can call nothing here. The web
 * app keeps doing `location.href = <Google>`.
 */
@CapacitorPlugin(name = "GoogleEnPestana")
public class GoogleEnPestanaPlugin extends Plugin {

    private static final String GOOGLE = "accounts.google.com";

    /**
     * @return true when the page was opened in a Custom Tab; null to let Capacitor
     *     do what it does with any other address
     */
    @Override
    public Boolean shouldOverrideLoad(Uri url) {
        // The whole authority: no userinfo, no port, no look-alike
        if (url == null || !"https".equals(url.getScheme()) || !GOOGLE.equals(url.getEncodedAuthority())) {
            return null;
        }
        try {
            new CustomTabsIntent.Builder()
                // The address carries the state of the sign-in: not offered for sharing
                .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
                .build()
                .launchUrl(getActivity(), url);
            return true;
        } catch (ActivityNotFoundException sinNavegador) {
            // A device with no browser at all: nothing to do here
            return null;
        }
    }
}
