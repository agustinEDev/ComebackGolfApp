package com.comebackgolf.app;

import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/**
 * Replaces Capacitor's core CapacitorHttp plugin, which the web app does not use.
 *
 * The core plugin sends native requests carrying the WebView cookies, httpOnly
 * ones included, and hands every response header back to JavaScript, Set-Cookie
 * included: injected script could then read the session tokens that httpOnly
 * keeps out of its reach in a browser. Plugins registered by the app replace core
 * plugins with the same name, so every call is rejected here.
 */
@CapacitorPlugin(name = "CapacitorHttp")
public class BlockedHttpPlugin extends Plugin {

    private static void bloquea(PluginCall call) {
        call.unavailable("CapacitorHttp is disabled in Comeback Golf");
    }

    @PluginMethod
    public void request(PluginCall call) { bloquea(call); }

    @PluginMethod
    public void get(PluginCall call) { bloquea(call); }

    @PluginMethod
    public void post(PluginCall call) { bloquea(call); }

    @PluginMethod
    public void put(PluginCall call) { bloquea(call); }

    @PluginMethod
    public void patch(PluginCall call) { bloquea(call); }

    @PluginMethod
    public void delete(PluginCall call) { bloquea(call); }
}
