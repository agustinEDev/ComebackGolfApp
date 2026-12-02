import AuthenticationServices
import Capacitor
import ReglasNativas
import WebKit

/**
 Opens Google's sign-in page in an authentication session (`ASWebAuthenticationSession`):
 a Safari sheet on top of the app that closes by itself when Google sends the user
 back to the return address (web ADR-014; the iOS choice is in docs/ios-google-sign-in.md).

 Google refuses to run inside a WebView, and Capacitor sends any other site to
 Safari, which leaves the user outside the app with a return the WebView never
 sees. The session stops at the return address the web page asked Google for, and
 hands it to the app, which loads it in the WebView: from there it is the web
 app's own flow, with its `state` and its PKCE verifier, which never left the WebView.

 It has no methods of its own, like the Android one: JavaScript reaches nothing
 here but what every Capacitor plugin inherits (listeners, of which it notifies
 none). The web app keeps doing `location.href = <Google>`.

 An https return needs iOS 17.4, the app's deployment target: there is no other path.
 */
@objc(GoogleEnPestanaPlugin)
public class GoogleEnPestanaPlugin: CAPPlugin, CAPBridgedPlugin, ASWebAuthenticationPresentationContextProviding {
    public let identifier = "GoogleEnPestanaPlugin"
    public let jsName = "GoogleEnPestana"
    public let pluginMethods: [CAPPluginMethod] = []

    /// The session in flight; a new trip replaces it
    private var sesion: ASWebAuthenticationSession?
    /// Which trip is the current one: the end of a replaced session is ignored
    private var intento = 0

    /**
     - Returns: true when the page was opened in a session; nil to let Capacitor do
       what it does with any other address
     */
    override public func shouldOverrideLoad(_ navigationAction: WKNavigationAction) -> NSNumber? {
        guard
            let url = navigationAction.request.url,
            let sitio = Sitio(bridge?.config.serverURL),
            let ida = IdaAGoogle.de(url, sitio: sitio)
        else {
            return nil
        }
        return abre(url, ida) ? true : nil
    }

    private func abre(_ url: URL, _ ida: IdaAGoogle) -> Bool {
        sesion?.cancel()
        intento += 1
        let este = intento
        let salida = Date()
        // Matched by host and path: only this session's own navigations, so the
        // returns of whoever signs in from Safari stay in Safari
        let nueva = ASWebAuthenticationSession(url: url, callback: .https(host: ida.host, path: ida.ruta)) { [weak self] vuelta, _ in
            DispatchQueue.main.async {
                self?.termina(este, ida, salida, vuelta)
            }
        }
        nueva.presentationContextProvider = self
        // The Google account the user already has in Safari, as a Custom Tab does on Android
        nueva.prefersEphemeralWebBrowserSession = false
        guard nueva.start() else {
            return false
        }
        sesion = nueva
        return true
    }

    private func termina(_ este: Int, _ ida: IdaAGoogle, _ salida: Date, _ vuelta: URL?) {
        guard este == intento else {
            return
        }
        sesion = nil
        guard
            let vuelta,
            SalidaAGoogle.sigueViva(desde: salida, ahora: Date()),
            let direccion = VueltaDeGoogle.direccion(de: vuelta, para: ida),
            let webView = bridge?.webView
        else {
            avisaDeQueVolvio()
            return
        }
        webView.load(URLRequest(url: direccion))
    }

    /**
     Cancelled, or a return that is not this trip's: the page that sent the user to
     Google is still there, with its button disabled until it sees the page again
     (web `useVueltaSinEntrar`). The sheet does not hide the page, so it is told
     with the event it also listens to.
     */
    private func avisaDeQueVolvio() {
        bridge?.webView?.evaluateJavaScript("window.dispatchEvent(new Event('focus'))")
    }

    public func presentationAnchor(for session: ASWebAuthenticationSession) -> ASPresentationAnchor {
        return bridge?.viewController?.view.window ?? ASPresentationAnchor()
    }
}
