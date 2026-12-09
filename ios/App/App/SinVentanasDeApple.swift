import ReglasNativas
import WebKit

/**
 Stands in front of the WebView's UI delegate (SinPreguntasDeCapacitor, which stands in
 front of Capacitor's) and refuses new windows to Apple's sign-in.

 `window.open` reaches the UI delegate, not the navigation policy, and Capacitor's
 delegate opens the address in Safari. Apple's sign-in (`appleid.apple.com/auth/…`) is
 refused and the page told it is back, as on a navigation (EntrarConApplePlugin): the
 web app never opens it in the iOS app, which uses the native sheet. Any other new
 window goes on as before.

 Every other call of the WebView goes to the next delegate as it is, by Objective-C
 forwarding, as SinPreguntasDeCapacitor does.
 */
final class SinVentanasDeApple: NSObject, WKUIDelegate {

    private weak var destino: (NSObject & WKUIDelegate)?

    init(destino: NSObject & WKUIDelegate) {
        self.destino = destino
    }

    func webView(
        _ webView: WKWebView,
        createWebViewWith configuration: WKWebViewConfiguration,
        for navigationAction: WKNavigationAction,
        windowFeatures: WKWindowFeatures
    ) -> WKWebView? {
        if EntradaConApple.esLaAutorizacionDeApple(navigationAction.request.url) {
            // The page that opened it is told the user is back, as on a navigation
            DispatchQueue.main.async { [weak webView] in
                webView?.evaluateJavaScript(AvisoALaPagina.deQueVolvio)
            }
            return nil
        }
        return destino?.webView?(webView, createWebViewWith: configuration, for: navigationAction, windowFeatures: windowFeatures)
    }

    override func responds(to selector: Selector!) -> Bool {
        return super.responds(to: selector) || (destino?.responds(to: selector) ?? false)
    }

    override func forwardingTarget(for selector: Selector!) -> Any? {
        if let destino, destino.responds(to: selector) {
            return destino
        }
        return super.forwardingTarget(for: selector)
    }
}
