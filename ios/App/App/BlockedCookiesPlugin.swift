import Capacitor

/**
 Replaces Capacitor's core CapacitorCookies plugin, which the web app does not use:
 it reads and writes the cookies of the WebView from JavaScript, the API's
 httpOnly __Host- session cookies included. The session cookies are set by the
 API alone. `CapacitorCookies.enabled: false` only stops it from patching
 `document.cookie`; the plugin itself stays callable, so every call is rejected here.
 */
@objc(BlockedCookiesPlugin)
public class BlockedCookiesPlugin: CAPPlugin, CAPBridgedPlugin {
    public let identifier = "BlockedCookiesPlugin"
    public let jsName = "CapacitorCookies"
    public let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "getCookies", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "setCookie", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "deleteCookie", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "clearCookies", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "clearAllCookies", returnType: CAPPluginReturnPromise)
    ]

    private func bloquea(_ call: CAPPluginCall) {
        call.unavailable("CapacitorCookies is disabled in Comeback Golf")
    }

    @objc func getCookies(_ call: CAPPluginCall) { bloquea(call) }
    @objc func setCookie(_ call: CAPPluginCall) { bloquea(call) }
    @objc func deleteCookie(_ call: CAPPluginCall) { bloquea(call) }
    @objc func clearCookies(_ call: CAPPluginCall) { bloquea(call) }
    @objc func clearAllCookies(_ call: CAPPluginCall) { bloquea(call) }
}
