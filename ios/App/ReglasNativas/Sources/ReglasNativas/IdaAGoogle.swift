import Foundation

/**
 A trip to Google's sign-in that the app opens in an authentication session
 (web ADR-014; the iOS choice is in docs/ios-google-sign-in.md).

 Google refuses to run inside a WebView. The web page keeps doing
 `location.href = <Google>`; the app only decides how that one page opens, and
 where the session stops: at the return address the web page itself asked Google
 for, if it is one of the site's two.
 */
public struct IdaAGoogle: Equatable {

    public static let google = "accounts.google.com"
    public static let oauth = "/o/oauth2/"

    /**
     The returns the session may stop at: the web's own, which the web page asks for
     on iOS today, and the app's, which it asks for on Android. An authentication
     session only sees its own navigations, so taking the web's address here does
     not take the returns of whoever signs in from Safari (an App Link would)
     */
    public static let vueltas = ["/auth/google/callback", "/auth/google/app-callback"]

    /// The host and the path of the return, as the session matches them
    public let host: String
    public let ruta: String
    /// The `state` of this sign-in, as the web page sent it to Google
    public let estado: String?

    /**
     - Parameters:
       - url: what the WebView is about to load
       - sitio: the site the app loads
     - Returns: nil when it is not Google's sign-in, over https, asking to return
       to one of the site's two return addresses: the app then does what it does
       with any other address
     */
    public static func de(_ url: URL, sitio: Sitio) -> IdaAGoogle? {
        guard
            let partes = URLComponents(url: url, resolvingAgainstBaseURL: false),
            partes.scheme == "https",
            partes.user == nil,
            partes.password == nil,
            partes.port == nil,
            partes.percentEncodedHost == google,
            partes.percentEncodedPath.hasPrefix(oauth),
            let elementos = partes.queryItems,
            let vuelta = unico("redirect_uri", en: elementos),
            let estado = opcional("state", en: elementos),
            let destino = URLComponents(string: vuelta),
            sitio.esSuya(destino),
            vueltas.contains(destino.percentEncodedPath),
            destino.percentEncodedQuery == nil,
            destino.fragment == nil
        else {
            return nil
        }
        return IdaAGoogle(host: sitio.host, ruta: destino.percentEncodedPath, estado: estado)
    }

    /// The value of a parameter that appears once; nil if it is missing or repeated
    private static func unico(_ nombre: String, en elementos: [URLQueryItem]) -> String? {
        let valores = elementos.filter { $0.name == nombre }
        return valores.count == 1 ? valores[0].value : nil
    }

    /// `.some(nil)` when the parameter is missing; nil (no trip) when it is repeated
    private static func opcional(_ nombre: String, en elementos: [URLQueryItem]) -> String?? {
        let valores = elementos.filter { $0.name == nombre }
        switch valores.count {
        case 0: return .some(nil)
        case 1: return .some(valores[0].value)
        default: return nil
        }
    }
}
