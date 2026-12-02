import ReglasNativas
import WebKit

/**
 The bridge only listens to the main frame of the site the app loads.

 Capacitor injects its JavaScript in the main frame only, but the message handler
 it listens on (`window.webkit.messageHandlers.bridge`) is offered to every frame:
 a frame of another origin inside the web app could call the plugins. On Android
 the bridge is limited to the main frame of the site by an origin rule; here every
 message is checked before it reaches Capacitor.
 */
final class SoloElSitio: NSObject, WKScriptMessageHandler {

    static let nombre = "bridge"

    private weak var destino: WKScriptMessageHandler?
    private let origen: Origen?

    init(destino: WKScriptMessageHandler, servidor: URL) {
        self.destino = destino
        self.origen = Origen(servidor)
    }

    func userContentController(_ controlador: WKUserContentController, didReceive mensaje: WKScriptMessage) {
        let marco = mensaje.frameInfo
        let delMarco = marco.securityOrigin
        guard
            marco.isMainFrame,
            let origen,
            origen.es(protocolo: delMarco.protocol, host: delMarco.host, puerto: delMarco.port)
        else {
            return
        }
        destino?.userContentController(controlador, didReceive: mensaje)
    }
}
