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
 sheet, `nonce_invalido` for a nonce that is not such a hash (no sheet is shown) and
 `fallo` for anything else, always with a fixed message that carries nothing of the
 person.

 One sheet at a time (UnaHojaALaVez): a new call replaces the open sheet, whose call
 fails; the new sheet is shown once the cancelled one has answered (or after a short
 wait). A sheet is never closed behind the person's back: they may be fetching a code
 in another app.

 Nothing it receives or returns is logged here, and Capacitor's own logging is off on
 iOS (`ios.loggingBehavior` = `none`): it would print every result sent to the page.

 It also keeps the WebView away from Apple's sign-in (`appleid.apple.com/auth/…`), in
 any frame: inside the iOS app the web app never goes there, and Capacitor would send
 it to Safari.
 */
@objc(EntrarConApplePlugin)
public class EntrarConApplePlugin: CAPPlugin, CAPBridgedPlugin, ASAuthorizationControllerDelegate {
    public let identifier = "EntrarConApplePlugin"
    public let jsName = "EntrarConApple"
    public let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "entra", returnType: CAPPluginReturnPromise)
    ]

    /// A call waiting for its sheet, and the window that sheet hangs from
    private struct Pendiente {
        let call: CAPPluginCall
        let ancla: AnclaDeApple
    }

    /// The open sheet and its call. Only touched on the main thread
    private var turno = UnaHojaALaVez<ASAuthorizationController, Pendiente>()

    /// `nonce`: the SHA-256 in lowercase hexadecimal of the web app's nonce
    @objc func entra(_ call: CAPPluginCall) {
        let nonce = call.getString("nonce")
        DispatchQueue.main.async { [weak self] in
            guard let self else {
                EntrarConApplePlugin.rechaza(call, .fallo)
                return
            }
            self.abre(call, nonce)
        }
    }

    private func abre(_ call: CAPPluginCall, _ nonce: String?) {
        guard EntradaConApple.esUnNonceValido(nonce), let nonce else {
            EntrarConApplePlugin.rechaza(call, .nonceInvalido)
            return
        }
        guard let ventana = ventanaDeLaApp() else {
            EntrarConApplePlugin.rechaza(call, .fallo)
            return
        }
        let peticion = ASAuthorizationAppleIDProvider().createRequest()
        peticion.requestedScopes = [.fullName, .email]
        // The hash as it is: Apple signs it into the id_token, the API hashes the raw one
        peticion.nonce = nonce
        let nuevo = ASAuthorizationController(authorizationRequests: [peticion])
        let ancla = AnclaDeApple(ventana)
        nuevo.delegate = self
        nuevo.presentationContextProvider = ancla
        // The page no longer waits for the old one (its button stays disabled while it
        // does): its late answer is dropped by the turn
        let comienzo = turno.empieza(nuevo, Pendiente(call: call, ancla: ancla))
        if let sustituida = comienzo.sustituida {
            if sustituida.mostrada {
                cierra(sustituida.hoja)
            }
            EntrarConApplePlugin.rechaza(sustituida.llamada.call, .fallo)
        }
        if comienzo.arrancaYa {
            nuevo.performRequests()
        }
    }

    /// Cancels a shown sheet. The one waiting is shown when it answers the cancel, or
    /// after a short wait if it never does: never in the same turn as the cancel
    private func cierra(_ vieja: ASAuthorizationController) {
        vieja.cancel()
        DispatchQueue.main.asyncAfter(deadline: .now() + EntradaConApple.esperaAlSustituir) { [weak self] in
            self?.turno.cerro(vieja)?.performRequests()
        }
    }

    public func authorizationController(
        controller: ASAuthorizationController,
        didCompleteWithAuthorization authorization: ASAuthorization
    ) {
        DispatchQueue.main.async { [weak self] in
            self?.responde(controller) { call in
                guard
                    let credencial = authorization.credential as? ASAuthorizationAppleIDCredential,
                    let respuesta = EntradaConApple.respuesta(
                        codigo: credencial.authorizationCode,
                        token: credencial.identityToken,
                        nombre: credencial.fullName
                    )
                else {
                    EntrarConApplePlugin.rechaza(call, .fallo)
                    return
                }
                call.resolve(respuesta)
            }
        }
    }

    public func authorizationController(controller: ASAuthorizationController, didCompleteWithError error: Error) {
        let nsError = error as NSError
        let fallo = EntradaConApple.falloDe(dominio: nsError.domain, codigo: nsError.code)
        let datos = EntradaConApple.datosDelFallo(dominio: nsError.domain, codigo: nsError.code)
        DispatchQueue.main.async { [weak self] in
            self?.responde(controller) { call in
                EntrarConApplePlugin.rechaza(call, fallo, datos: datos)
            }
        }
    }

    /// The open sheet's answer reaches its call, once; a cancelled sheet's answer shows
    /// the sheet waiting for it; anything else is dropped. On the main thread
    private func responde(_ controller: ASAuthorizationController, _ con: (CAPPluginCall) -> Void) {
        if let pendiente = turno.termina(controller) {
            con(pendiente.call)
        } else {
            turno.cerro(controller)?.performRequests()
        }
    }

    /// The only rejection: a fixed message, the code the web app reads and, for an Apple
    /// error, its numeric code (`datos`, for Sentry)
    private static func rechaza(_ call: CAPPluginCall, _ fallo: EntradaConApple.Fallo, datos: [String: Any]? = nil) {
        call.reject(mensaje(fallo), fallo.rawValue, nil, datos)
    }

    private static func mensaje(_ fallo: EntradaConApple.Fallo) -> String {
        switch fallo {
        case .cancelado: return "Sign in with Apple was cancelled"
        case .nonceInvalido: return "nonce must be 64 lowercase hexadecimal characters"
        case .fallo: return "Sign in with Apple failed"
        }
    }

    /// - Returns: true (cancelled, and not sent to Safari) for Apple's sign-in; nil to
    ///   let Capacitor do what it does with any other address
    override public func shouldOverrideLoad(_ navigationAction: WKNavigationAction) -> NSNumber? {
        guard EntradaConApple.esLaAutorizacionDeApple(navigationAction.request.url) else {
            return nil
        }
        // The page that went there is still the one shown: it is told the user is back.
        // Not for an iframe: the page itself did not go anywhere
        if EntradaConApple.avisaALaPagina(destinoPrincipal: navigationAction.targetFrame?.isMainFrame) {
            DispatchQueue.main.async { [weak self] in
                self?.avisaALaPaginaDeQueVolvio()
            }
        }
        return true
    }
}

/// Where the sheet appears: the window found before the sheet was asked for
private final class AnclaDeApple: NSObject, ASAuthorizationControllerPresentationContextProviding {

    private let ventana: UIWindow

    init(_ ventana: UIWindow) {
        self.ventana = ventana
    }

    func presentationAnchor(for controller: ASAuthorizationController) -> ASPresentationAnchor {
        return ventana
    }
}
