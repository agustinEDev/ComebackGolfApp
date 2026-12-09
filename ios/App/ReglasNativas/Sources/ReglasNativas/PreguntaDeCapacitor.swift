import Foundation

/**
 The `window.prompt` calls that Capacitor's bridge script makes to talk to native
 code without the bridge: `{"type":"CapacitorCookies.get"}` and
 `{"type":"CapacitorCookies.set","action":…,"domain":…}` (native-bridge.js).

 Capacitor's UI delegate answers them through its cookie manager, which never sees
 the checks of the bridge (SoloElSitio, PuertaDelPuente): any frame could write any
 cookie, HttpOnly included, for any domain, or crash the app with a malformed one.
 The app does not use them, so they are answered with nothing.

 Read as Capacitor reads them (UTF-8 JSON, an object with a string `type`); any
 type starting with "Capacitor" counts, so a newer prompt of Capacitor is covered too.
 */
public enum PreguntaDeCapacitor {

    public static func esSuya(_ pregunta: String) -> Bool {
        guard
            let datos = pregunta.data(using: .utf8, allowLossyConversion: false),
            let objeto = try? JSONSerialization.jsonObject(with: datos, options: .fragmentsAllowed),
            let carga = objeto as? [String: Any],
            let tipo = carga["type"] as? String
        else {
            return false
        }
        return tipo.hasPrefix("Capacitor")
    }
}
