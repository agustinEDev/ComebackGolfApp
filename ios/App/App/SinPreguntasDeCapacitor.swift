import ReglasNativas
import WebKit

/**
 Stands in front of Capacitor's UI delegate and keeps its cookie prompts away from
 native code (see PreguntaDeCapacitor): those are answered with nothing.

 Every other call of the WebView (alerts, confirmations, ordinary prompts, new
 windows, camera and motion permissions…) goes to Capacitor's delegate as it is, by
 Objective-C forwarding: what Capacitor implements, today or after an upgrade,
 keeps working without being listed here.
 */
final class SinPreguntasDeCapacitor: NSObject, WKUIDelegate {

    private weak var destino: (NSObject & WKUIDelegate)?

    init(destino: NSObject & WKUIDelegate) {
        self.destino = destino
    }

    func webView(
        _ webView: WKWebView,
        runJavaScriptTextInputPanelWithPrompt prompt: String,
        defaultText: String?,
        initiatedByFrame frame: WKFrameInfo,
        completionHandler: @escaping (String?) -> Void
    ) {
        if PreguntaDeCapacitor.esSuya(prompt) {
            completionHandler(nil)
            return
        }
        guard let destino, destino.responds(to: #selector(webView(_:runJavaScriptTextInputPanelWithPrompt:defaultText:initiatedByFrame:completionHandler:))) else {
            completionHandler(nil)
            return
        }
        destino.webView?(
            webView,
            runJavaScriptTextInputPanelWithPrompt: prompt,
            defaultText: defaultText,
            initiatedByFrame: frame,
            completionHandler: completionHandler
        )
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
