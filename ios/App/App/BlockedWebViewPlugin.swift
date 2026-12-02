import Capacitor

/**
 Replaces Capacitor's core WebView plugin, which the web app does not use: it lets
 JavaScript change where the app serves its pages from, and persist that change
 across restarts. Injected script could use it to stay in the app.
 */
@objc(BlockedWebViewPlugin)
public class BlockedWebViewPlugin: CAPPlugin, CAPBridgedPlugin {
    public let identifier = "BlockedWebViewPlugin"
    public let jsName = "WebView"
    public let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "setServerAssetPath", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "setServerBasePath", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "getServerBasePath", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "persistServerBasePath", returnType: CAPPluginReturnPromise)
    ]

    private func bloquea(_ call: CAPPluginCall) {
        call.unavailable("The WebView plugin is disabled in Comeback Golf")
    }

    @objc func setServerAssetPath(_ call: CAPPluginCall) { bloquea(call) }
    @objc func setServerBasePath(_ call: CAPPluginCall) { bloquea(call) }
    @objc func getServerBasePath(_ call: CAPPluginCall) { bloquea(call) }
    @objc func persistServerBasePath(_ call: CAPPluginCall) { bloquea(call) }
}
