import AuthenticationServices
import Capacitor
import ReglasNativas
import UIKit
import WebKit

/**
 «Sign in with Apple» in the system's own sheet (web ADR-016, API ADR-060;
 docs/ios-apple-sign-in.md).

 The web app calls `EntrarConApple.entra({ nonce })` with the SHA-256, in lowercase
 hexadecimal, of a nonce it keeps. The sheet asks Apple for the name and the email
 with that hash as the request's nonce, and the promise resolves with
 `{ authorizationCode, identityToken, givenName?, familyName? }`, which the web app
 sends to the API. It fails with the code `cancelado` when the person closes the
 sheet, `ocupado` while another one is open, `nonce_invalido` for a nonce that is not
 such a hash (no sheet is shown) and `fallo` for anything else, always with a message
 that carries nothing of the person.

 Nothing it receives or returns is logged: codes, tokens and names go only to the page.

 It also keeps the WebView away from appleid.apple.com, in any frame: inside the iOS
 app the web app never goes there, and Capacitor would send it to Safari.
 */
@objc(EntrarConApplePlugin)
public class EntrarConApplePlugin: CAPPlugin, CAPBridgedPlugin, ASAuthorizationControllerDelegate,
    ASAuthorizationControllerPresentationContextProviding {
    public let identifier = "EntrarConApplePlugin"
    public let jsName = "EntrarConApple"
    public let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "entra", returnType: CAPPluginReturnPromise)
    ]

    // Only touched on the main thread

    /// The call of the sheet that is open: one at a time
    private var enCurso: CAPPluginCall?
    /// The sheet's controller (it holds its delegate weakly; this keeps it alive)
    private var controlador: ASAuthorizationController?
    /// The window the sheet hangs from
    private var ventana: UIWindow?

    /// `nonce`: the SHA-256 in lowercase hexadecimal of the web app's nonce
    @objc func entra(_ call: CAPPluginCall) {
        let nonce = call.getString("nonce")
        DispatchQueue.main.async { [weak self] in
            self?.abre(call, nonce)
        }
    }

    private func abre(_ call: CAPPluginCall, _ nonce: String?) {
        guard enCurso == nil else {
            rechaza(call, .ocupado)
            return
        }
        guard EntradaConApple.esUnNonceValido(nonce), let nonce else {
            rechaza(call, .nonceInvalido)
            return
        }
        guard let ventana = ventanaDeLaApp() else {
            rechaza(call, .fallo)
            return
        }
        let peticion = ASAuthorizationAppleIDProvider().createRequest()
        peticion.requestedScopes = [.fullName, .email]
        // The hash as it is: Apple signs it into the id_token, the API hashes the raw one
        peticion.nonce = nonce
        let nuevo = ASAuthorizationController(authorizationRequests: [peticion])
        nuevo.delegate = self
        nuevo.presentationContextProvider = self
        enCurso = call
        controlador = nuevo
        self.ventana = ventana
        nuevo.performRequests()
    }

    public func authorizationController(
        controller: ASAuthorizationController,
        didCompleteWithAuthorization authorization: ASAuthorization
    ) {
        guard let call = termina(controller) else {
            return
        }
        guard
            let credencial = authorization.credential as? ASAuthorizationAppleIDCredential,
            let respuesta = EntradaConApple.respuesta(
                codigo: credencial.authorizationCode,
                token: credencial.identityToken,
                nombre: credencial.fullName
            )
        else {
            rechaza(call, .fallo)
            return
        }
        call.resolve(respuesta)
    }

    public func authorizationController(controller: ASAuthorizationController, didCompleteWithError error: Error) {
        guard let call = termina(controller) else {
            return
        }
        let nsError = error as NSError
        rechaza(call, EntradaConApple.falloDe(dominio: nsError.domain, codigo: nsError.code))
    }

    public func presentationAnchor(for controller: ASAuthorizationController) -> ASPresentationAnchor {
        // Set before the request is performed; the fallback only if the scene went away
        return ventana ?? ventanaDeLaApp() ?? UIWindow()
    }

    /// The call of this sheet, once: an answer from a sheet that is not the open one is dropped
    private func termina(_ controller: ASAuthorizationController) -> CAPPluginCall? {
        guard controller === controlador, let call = enCurso else {
            return nil
        }
        enCurso = nil
        controlador = nil
        ventana = nil
        return call
    }

    /// A message with nothing of the person, and the code the web app reads
    private func rechaza(_ call: CAPPluginCall, _ fallo: EntradaConApple.Fallo) {
        let mensajes: [EntradaConApple.Fallo: String] = [
            .cancelado: "Sign in with Apple was cancelled",
            .ocupado: "Sign in with Apple is already open",
            .nonceInvalido: "nonce must be 64 lowercase hexadecimal characters",
            .fallo: "Sign in with Apple failed"
        ]
        call.reject(mensajes[fallo] ?? "Sign in with Apple failed", fallo.rawValue)
    }

    /// The window of the WebView, or the key window of the app's scene
    private func ventanaDeLaApp() -> UIWindow? {
        if let ventana = bridge?.webView?.window {
            return ventana
        }
        let escenas = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        return escenas.lazy.compactMap { $0.keyWindow ?? $0.windows.first }.first
    }

    /// - Returns: true (cancelled, and not sent to Safari) for appleid.apple.com; nil
    ///   to let Capacitor do what it does with any other address
    override public func shouldOverrideLoad(_ navigationAction: WKNavigationAction) -> NSNumber? {
        return EntradaConApple.esDeApple(navigationAction.request.url) ? true : nil
    }
}
