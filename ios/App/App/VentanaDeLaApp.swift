import Capacitor
import ReglasNativas
import UIKit

/// What the plugins that show a system sheet over the app share
extension CAPPlugin {

    /// The window of the WebView, or the key window of the app's scene; nil if there is none
    func ventanaDeLaApp() -> UIWindow? {
        if let ventana = bridge?.webView?.window {
            return ventana
        }
        let escenas = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        return escenas.lazy.compactMap { $0.keyWindow ?? $0.windows.first }.first
    }

    /**
     Tells the page that the user is back without having signed in: the page that sent
     them away keeps its button disabled until it sees the page again (web
     `useVueltaSinEntrar`), and listens to this event too.
     */
    func avisaALaPaginaDeQueVolvio() {
        bridge?.webView?.evaluateJavaScript(AvisoALaPagina.deQueVolvio)
    }
}
