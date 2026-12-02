import Capacitor
import ReglasNativas
import UIKit

/**
 The status bar follows the theme the web app shows, as on Android.

 The web app picks its theme: the system's by default, or the one chosen with its
 switch, which iOS cannot know. It tells this plugin each time it applies one
 (`globalThis.Capacitor.Plugins.BarrasDelSistema.ponTema({ tema })`).

 Its one method takes one of two words and only changes colours: the colour of the
 status bar text and the background the WebView shows where the page does not
 paint (behind the page, and when it bounces). It is the only method of ours the
 web app can call (see the security table in the README).
 */
@objc(BarrasDelSistemaPlugin)
public class BarrasDelSistemaPlugin: CAPPlugin, CAPBridgedPlugin {
    public let identifier = "BarrasDelSistemaPlugin"
    public let jsName = "BarrasDelSistema"
    public let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "ponTema", returnType: CAPPluginReturnPromise)
    ]

    static let fondoClaro = UIColor(red: 0xF8 / 255, green: 0xF7 / 255, blue: 0xF2 / 255, alpha: 1)
    static let fondoOscuro = UIColor(red: 0x22 / 255, green: 0x2D / 255, blue: 0x24 / 255, alpha: 1)

    /// The brand background of the system theme, until the web app speaks
    static let fondoDelSistema = UIColor { rasgos in
        rasgos.userInterfaceStyle == .dark ? fondoOscuro : fondoClaro
    }

    /// `tema`: "claro" or "oscuro", nothing else.
    @objc func ponTema(_ call: CAPPluginCall) {
        guard let tema = Tema(call.getString("tema")) else {
            call.reject("tema must be \"claro\" or \"oscuro\"")
            return
        }
        DispatchQueue.main.async { [weak self] in
            let oscuro = tema == .oscuro
            if let vista = self?.bridge?.viewController as? CAPBridgeViewController {
                // Light text on the dark theme, dark text on the light one
                vista.setStatusBarStyle(oscuro ? .lightContent : .darkContent)
            }
            if let webView = self?.bridge?.webView {
                let fondo = oscuro ? Self.fondoOscuro : Self.fondoClaro
                webView.backgroundColor = fondo
                webView.scrollView.backgroundColor = fondo
            }
            call.resolve()
        }
    }
}
