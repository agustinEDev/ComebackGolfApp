import Capacitor
import UIKit

/**
 The Capacitor screen of the app, hardened as the Android MainActivity is.
 */
class MainViewController: CAPBridgeViewController {

    /// Kept here: the WebView holds its UI delegate weakly
    private var sinPreguntasDeCapacitor: SinPreguntasDeCapacitor?
    private var sinVentanasDeApple: SinVentanasDeApple?
    /// Marks the new folders once a page has loaded (see SinCopiaDeSeguridad)
    private var alCargar: NSKeyValueObservation?

    /// Before the first page loads: the bridge is built, the WebView has loaded nothing yet
    override open func capacitorDidLoad() {
        // Without a bridge none of the hardening below would be installed
        guard let bridge else {
            fatalError("The Capacitor bridge did not load: the app cannot be hardened")
        }
        // Registered over the core plugins of the same name: from now on every call
        // from JavaScript reaches a blocking plugin (see each class for why)
        bridge.registerPluginInstance(BlockedHttpPlugin())
        bridge.registerPluginInstance(BlockedCookiesPlugin())
        bridge.registerPluginInstance(BlockedWebViewPlugin())
        // Not a replacement: how Google's sign-in page opens (see the class)
        bridge.registerPluginInstance(GoogleEnPestanaPlugin())
        // Apple's sign-in sheet, and appleid.apple.com kept out of the WebView (see the class)
        bridge.registerPluginInstance(EntrarConApplePlugin())
        bridge.registerPluginInstance(BarrasDelSistemaPlugin())
        // Push notifications and the icon number (web ADR-018)
        bridge.registerPluginInstance(AvisosDelMovilPlugin())
        // The system share sheet with the image of a share (web ADR-020)
        bridge.registerPluginInstance(CompartirDelMovilPlugin())

        soloElSitioLlegaAlPuente(bridge)
        cierraLasPreguntasDeCapacitor(bridge)

        alCargar = webView?.observe(\.isLoading, options: [.new]) { _, cambio in
            if cambio.newValue == false {
                SinCopiaDeSeguridad.marca()
            }
        }

        // Until the page paints, the WebView shows its own background: the brand one
        // of the system theme. capacitor.config.json can only give one colour, the light one
        let fondo = BarrasDelSistemaPlugin.fondoDelSistema
        view.backgroundColor = fondo
        webView?.backgroundColor = fondo
        webView?.scrollView.backgroundColor = fondo
    }

    /// Capacitor's UI delegate, put behind SinPreguntasDeCapacitor and SinVentanasDeApple
    private func cierraLasPreguntasDeCapacitor(_ bridge: CAPBridgeProtocol) {
        guard let puente = bridge as? CapacitorBridge else {
            fatalError("The Capacitor bridge is not the expected one: its cookie prompts cannot be closed")
        }
        let manejador = puente.webViewDelegationHandler
        let sinPreguntas = SinPreguntasDeCapacitor(destino: manejador)
        sinPreguntasDeCapacitor = sinPreguntas
        // In front of both: no new window to Apple's sign-in (see the class)
        let sinVentanas = SinVentanasDeApple(destino: sinPreguntas)
        sinVentanasDeApple = sinVentanas
        webView?.uiDelegate = sinVentanas
    }

    /// The message handler of the bridge, put back behind the check of SoloElSitio
    private func soloElSitioLlegaAlPuente(_ bridge: CAPBridgeProtocol) {
        guard let puente = bridge as? CapacitorBridge else {
            fatalError("The Capacitor bridge is not the expected one: the bridge check cannot be installed")
        }
        let manejador = puente.webViewDelegationHandler
        let controlador = manejador.contentController
        controlador.removeScriptMessageHandler(forName: SoloElSitio.nombre)
        controlador.add(
            SoloElSitio(destino: manejador, servidor: bridge.config.serverURL),
            name: SoloElSitio.nombre
        )
    }
}
