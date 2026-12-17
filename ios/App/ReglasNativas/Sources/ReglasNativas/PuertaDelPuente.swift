/**
 What a message from the site may ask of native code.

 Capacitor finds the plugin of a call by its name and, if no plugin has that name,
 builds one from any Objective-C class name it is sent
 (`NSClassFromString(call.pluginId)` in `CapacitorBridge.handleJSCall`). A call to
 `CAPHttpPlugin` would put the core HTTP plugin back, over the blocking one, under
 its own name. So the bridge only lets through calls to the plugins the web app
 uses, by the name it uses, and never a Cordova call (the app has no Cordova plugin).

 The blocking plugins stay registered all the same: if this list ever grew by
 mistake, they would still reject every call.
 */
public enum PuertaDelPuente {

    /**
     `BarrasDelSistema`, which the web app tells its theme (web `tema.js`),
     `EntrarConApple`, which opens Apple's sign-in sheet (web `appleSignIn.js`),
     `AvisosDelMovil`, push notifications and the icon number (web `avisosDelMovil.js`),
     `CompartirDelMovil`, the system share sheet (web `compartirDelMovil.js`), and
     `Console`, which Capacitor's own bridge script calls to log. Nothing else: not
     `CapacitorHttp`, `CapacitorCookies`, `WebView` or `SystemBars`, which the web
     app does not use, and not `GoogleEnPestana`, which has no method
     */
    public static let permitidos: Set<String> = ["AvisosDelMovil", "BarrasDelSistema", "CompartirDelMovil", "Console", "EntrarConApple"]

    /**
     - Parameters:
       - tipo: the `type` of the message (`message`, `js.error`, `cordova`)
       - plugin: its `pluginId`
     - Returns: whether the message reaches Capacitor. A JavaScript error is only logged
     */
    public static func deja(tipo: String?, plugin: String?) -> Bool {
        switch tipo {
        case "message":
            return plugin.map(permitidos.contains) ?? false
        case "js.error":
            return true
        default:
            return false
        }
    }
}
