import Capacitor

/**
 Replaces Capacitor's core CapacitorHttp plugin, which the web app does not use.

 The core plugin sends native requests carrying the WebView cookies, httpOnly ones
 included, and hands every response header back to JavaScript, Set-Cookie
 included: injected script could then read the session tokens that httpOnly keeps
 out of its reach in a browser. `CapacitorHttp.enabled: false` only stops it from
 patching `fetch`; the plugin itself stays callable. Registered over it under the
 same name (MainViewController), every call is rejected here.
 */
@objc(BlockedHttpPlugin)
public class BlockedHttpPlugin: CAPPlugin, CAPBridgedPlugin {
    public let identifier = "BlockedHttpPlugin"
    public let jsName = "CapacitorHttp"
    public let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "request", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "get", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "post", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "put", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "patch", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "delete", returnType: CAPPluginReturnPromise)
    ]

    private func bloquea(_ call: CAPPluginCall) {
        call.unavailable("CapacitorHttp is disabled in Comeback Golf")
    }

    @objc func request(_ call: CAPPluginCall) { bloquea(call) }
    @objc func get(_ call: CAPPluginCall) { bloquea(call) }
    @objc func post(_ call: CAPPluginCall) { bloquea(call) }
    @objc func put(_ call: CAPPluginCall) { bloquea(call) }
    @objc func patch(_ call: CAPPluginCall) { bloquea(call) }
    @objc func delete(_ call: CAPPluginCall) { bloquea(call) }
}
