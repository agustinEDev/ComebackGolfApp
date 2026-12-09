import Foundation

/**
 What the native «Sign in with Apple» sheet takes from the web app and gives back
 (web ADR-016, API ADR-060; docs/ios-apple-sign-in.md).

 The web app calls `EntrarConApple.entra({ nonce })` with the SHA-256, in lowercase
 hexadecimal, of a nonce it keeps; the sheet puts that hash in the request as it is,
 and Apple signs it into the `id_token`. The API checks it against the raw nonce,
 which never leaves the web app.

 Plain Foundation, so `swift test` runs it on the Mac: the plugin only wires it to
 AuthenticationServices.
 */
public enum EntradaConApple {

    /// Apple's sign-in host: the WebView never loads it (the sheet is native)
    public static let apple = "appleid.apple.com"

    /// `ASAuthorizationError.errorDomain` and `ASAuthorizationError.Code.canceled`, as
    /// written (the tests check them against the SDK)
    public static let dominioDelError = "com.apple.AuthenticationServices.AuthorizationError"
    public static let cancelado = 1001

    /// How a call fails, as the web app reads `error.code` (web `esCancelacionDeApple`
    /// takes `cancelado` as the person closing the sheet, not a failure)
    public enum Fallo: String {
        /// The person closed the sheet
        case cancelado
        /// The nonce is not a SHA-256 in lowercase hexadecimal: no sheet is shown
        case nonceInvalido = "nonce_invalido"
        /// Anything else: Apple failed, no window, no code or token, or a sheet replaced by
        /// a newer call
        case fallo
    }

    /// How long a new sheet waits for the one it replaced to answer its cancel before it
    /// is shown anyway (see UnaHojaALaVez)
    public static let esperaAlSustituir: TimeInterval = 0.5

    /// The SHA-256 of the web app's nonce: 64 lowercase hexadecimal characters, nothing else
    public static func esUnNonceValido(_ nonce: String?) -> Bool {
        guard let nonce else { return false }
        let utf8 = Array(nonce.utf8)
        return utf8.count == 64 && utf8.allSatisfy { (0x30...0x39).contains($0) || (0x61...0x66).contains($0) }
    }

    /**
     - Parameters:
       - dominio: the `NSError` domain of the failure
       - codigo: its code
     - Returns: `cancelado` only for the sheet closed by the person; `fallo` for the rest
     */
    public static func falloDe(dominio: String, codigo: Int) -> Fallo {
        return dominio == dominioDelError && codigo == cancelado ? .cancelado : .fallo
    }

    /**
     What goes with a failure for the web app to report (Sentry): Apple's numeric error
     code, and only for an Apple error. Nothing of the person.

     - Returns: `["codigo": n]`, or nil for an error that is not Apple's
     */
    public static func datosDelFallo(dominio: String, codigo: Int) -> [String: Any]? {
        return dominio == dominioDelError ? ["codigo": codigo] : nil
    }

    /**
     Whether a cancelled navigation to Apple's sign-in is told to the page: when it was
     the page itself going there (the main frame, or a new window), not an iframe.

     - Parameter destinoPrincipal: `navigationAction.targetFrame?.isMainFrame` (nil: a new window)
     */
    public static func avisaALaPagina(destinoPrincipal: Bool?) -> Bool {
        return destinoPrincipal != false
    }

    /**
     What the promise resolves with: the authorization code and the identity token as
     text, and the name only when Apple gives it (the first time, and only what the
     person did not delete).

     - Returns: nil (a `fallo`) without a code or a token in UTF-8
     */
    public static func respuesta(
        codigo: Data?,
        token: Data?,
        nombre: PersonNameComponents?
    ) -> [String: String]? {
        guard
            let codigo = codigo.flatMap({ String(data: $0, encoding: .utf8) }),
            !codigo.isEmpty,
            let token = token.flatMap({ String(data: $0, encoding: .utf8) }),
            !token.isEmpty
        else {
            return nil
        }
        var respuesta = ["authorizationCode": codigo, "identityToken": token]
        if let nombrePropio = limpio(nombre?.givenName) {
            respuesta["givenName"] = nombrePropio
        }
        if let apellido = limpio(nombre?.familyName) {
            respuesta["familyName"] = apellido
        }
        return respuesta
    }

    /// The paths of Apple's sign-in on its host: `/auth` and everything under it
    public static let autorizacion = "/auth"

    /**
     Whether the WebView is about to load, or open in a new window, Apple's sign-in
     (`https://appleid.apple.com/auth/…`): it is refused. The web app never goes there
     inside the iOS app (it uses the sheet); this keeps Capacitor from sending it to
     Safari, where the return would land outside the app. Any other page of that host
     (the account pages) is left to Capacitor, which opens it in Safari.
     */
    public static func esLaAutorizacionDeApple(_ url: URL?) -> Bool {
        guard
            let url,
            let partes = URLComponents(url: url.standardized, resolvingAgainstBaseURL: false),
            var host = partes.host?.lowercased()
        else {
            return false
        }
        while host.hasSuffix(".") {
            host.removeLast()
        }
        let ruta = partes.path
        return host == apple && (ruta == autorizacion || ruta.hasPrefix(autorizacion + "/"))
    }

    /// A name with no spaces around it; nil when there is none
    private static func limpio(_ texto: String?) -> String? {
        let recortado = texto?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        return recortado.isEmpty ? nil : recortado
    }
}
