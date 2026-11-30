package com.comebackgolf.app;

import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/**
 * Replaces Capacitor's core WebView plugin, which the web app does not use: it lets
 * JavaScript change where the app serves its pages from, and persist that change
 * across restarts. Injected script could use it to stay in the app.
 */
@CapacitorPlugin(name = "WebView")
public class BlockedWebViewPlugin extends Plugin {

    private static void bloquea(PluginCall call) {
        call.unavailable("The WebView plugin is disabled in Comeback Golf");
    }

    @PluginMethod
    public void setServerAssetPath(PluginCall call) { bloquea(call); }

    @PluginMethod
    public void setServerBasePath(PluginCall call) { bloquea(call); }

    @PluginMethod
    public void getServerBasePath(PluginCall call) { bloquea(call); }

    @PluginMethod
    public void persistServerBasePath(PluginCall call) { bloquea(call); }
}
