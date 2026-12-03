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
 fails; a sheet left open across the background is closed if it has not answered
 shortly after the app is back.

 Nothing it receives or returns is logged here, and Capacitor's own logging is off on
 iOS (`ios.loggingBehavior` = `none`): it would print every result sent to the page.

 It also keeps the WebView away from appleid.apple.com, in any frame: inside the iOS
 app the web app never goes there, and Capacitor would send it to Safari.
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
    private var avisos: [NSObjectProtocol] = []

    override public func load() {
        let centro = NotificationCenter.default
        avisos = [
            centro.addObserver(forName: UIApplication.didEnterBackgroundNotification, object: nil, queue: .main) { [weak self] _ in
                self?.turno.alFondo()
            },
            centro.addObserver(forName: UIApplication.willEnterForegroundNotification, object: nil, queue: .main) { [weak self] _ in
                self?.alVolver()
            }
        ]
    }

    deinit {
        avisos.forEach(NotificationCenter.default.removeObserver)
    }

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
        if let sustituida = turno.empieza(nuevo, Pendiente(call: call, ancla: ancla)) {
            sustituida.hoja.cancel()
            EntrarConApplePlugin.rechaza(sustituida.llamada.call, .fallo)
        }
        nuevo.performRequests()
    }

    public func authorizationController(
        controller: ASAuthorizationController,
        didCompleteWithAuthorization authorization: ASAuthorization
    ) {
        guard let pendiente = turno.termina(controller) else {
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
            EntrarConApplePlugin.rechaza(pendiente.call, .fallo)
            return
        }
        pendiente.call.resolve(respuesta)
    }

    public func authorizationController(controller: ASAuthorizationController, didCompleteWithError error: Error) {
        guard let pendiente = turno.termina(controller) else {
            return
        }
        let nsError = error as NSError
        EntrarConApplePlugin.rechaza(pendiente.call, EntradaConApple.falloDe(dominio: nsError.domain, codigo: nsError.code))
    }

    /// Back from the background with the sheet still open: a little longer to answer, then closed
    private func alVolver() {
        guard let hoja = turno.alVolver() else {
            return
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + EntradaConApple.esperaAlVolver) { [weak self] in
            guard let pendiente = self?.turno.termina(hoja) else {
                return
            }
            hoja.cancel()
            EntrarConApplePlugin.rechaza(pendiente.call, .fallo)
        }
    }

    /// The only rejection: a fixed message and the code the web app reads
    private static func rechaza(_ call: CAPPluginCall, _ fallo: EntradaConApple.Fallo) {
        call.reject(mensaje(fallo), fallo.rawValue)
    }

    private static func mensaje(_ fallo: EntradaConApple.Fallo) -> String {
        switch fallo {
        case .cancelado: return "Sign in with Apple was cancelled"
        case .nonceInvalido: return "nonce must be 64 lowercase hexadecimal characters"
        case .fallo: return "Sign in with Apple failed"
        }
    }

    /// - Returns: true (cancelled, and not sent to Safari) for appleid.apple.com; nil
    ///   to let Capacitor do what it does with any other address
    override public func shouldOverrideLoad(_ navigationAction: WKNavigationAction) -> NSNumber? {
        guard EntradaConApple.esDeApple(navigationAction.request.url) else {
            return nil
        }
        // The page that went there is still the one shown: it is told the user is back
        DispatchQueue.main.async { [weak self] in
            self?.avisaALaPaginaDeQueVolvio()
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
