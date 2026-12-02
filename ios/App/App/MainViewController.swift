import Capacitor
import UIKit

/**
 The Capacitor screen of the app, hardened as the Android MainActivity is.
 */
class MainViewController: CAPBridgeViewController {

    /// Before the first page loads: the bridge is built, the WebView has loaded nothing yet
    override open func capacitorDidLoad() {
        guard let bridge else {
            return
        }
        // Registered over the core plugins of the same name: from now on every call
        // from JavaScript reaches a blocking plugin (see each class for why)
        bridge.registerPluginInstance(BlockedHttpPlugin())
        bridge.registerPluginInstance(BlockedCookiesPlugin())
        bridge.registerPluginInstance(BlockedWebViewPlugin())
        // Not a replacement: how Google's sign-in page opens (see the class)
        bridge.registerPluginInstance(GoogleEnPestanaPlugin())
        bridge.registerPluginInstance(BarrasDelSistemaPlugin())

        soloElSitioLlegaAlPuente(bridge)

        // Until the page paints, the WebView shows its own background: the brand one
        // of the system theme. capacitor.config.json can only give one colour, the light one
        let fondo = BarrasDelSistemaPlugin.fondoDelSistema
        view.backgroundColor = fondo
        webView?.backgroundColor = fondo
        webView?.scrollView.backgroundColor = fondo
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
