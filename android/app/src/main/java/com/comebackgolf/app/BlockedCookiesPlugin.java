package com.comebackgolf.app;

import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/**
 * Replaces Capacitor's core CapacitorCookies plugin, which the web app does not
 * use: it lets JavaScript write cookies for any domain, the API's __Host- session
 * cookies included. The session cookies are set by the API alone.
 */
@CapacitorPlugin(name = "CapacitorCookies")
public class BlockedCookiesPlugin extends Plugin {

    private static void bloquea(PluginCall call) {
        call.unavailable("CapacitorCookies is disabled in Comeback Golf");
    }

    @PluginMethod
    public void getCookies(PluginCall call) { bloquea(call); }

    @PluginMethod
    public void setCookie(PluginCall call) { bloquea(call); }

    @PluginMethod
    public void deleteCookie(PluginCall call) { bloquea(call); }

    @PluginMethod
    public void clearCookies(PluginCall call) { bloquea(call); }

    @PluginMethod
    public void clearAllCookies(PluginCall call) { bloquea(call); }
}
