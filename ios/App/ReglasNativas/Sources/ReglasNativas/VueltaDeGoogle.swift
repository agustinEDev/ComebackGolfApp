import Foundation

/**
 The return from Google's sign-in, which the authentication session hands back
 to the app: the only address the app loads that does not come from the web page.

 Nothing in it is trusted: the web page rejects a return whose `state` is not the
 one it stored, and a code is useless without the PKCE verifier, which never
 leaves the WebView. Even so, the app only loads what it checked, rebuilt.
 */
public enum VueltaDeGoogle {

    /// Longer than any real return
    public static let largoMaximo = 4096

    /// What a query written by Google is made of: no `#`, no spaces, no controls
    private static let consulta = try! NSRegularExpression(pattern: "^[A-Za-z0-9%&=._~+/:-]*$")

    /**
     - Parameters:
       - vuelta: the address the session stopped at
       - ida: the trip it is the return of
     - Returns: the address to load in the WebView, or nil if it is not the return
       of that trip: another site, another path, another `state`
     */
    public static func direccion(de vuelta: URL, para ida: IdaAGoogle) -> URL? {
        guard
            let partes = URLComponents(url: vuelta, resolvingAgainstBaseURL: false),
            partes.scheme == "https",
            partes.user == nil,
            partes.password == nil,
            partes.port == nil,
            partes.percentEncodedHost == ida.host,
            partes.percentEncodedPath == ida.ruta
        else {
            return nil
        }
        let texto = partes.percentEncodedQuery
        if let texto {
            let todo = NSRange(texto.startIndex..., in: texto)
            guard consulta.firstMatch(in: texto, range: todo) != nil else { return nil }
        }
        // Its `state`, once: a return with another one is not this trip's
        let estados = (partes.queryItems ?? []).filter { $0.name == "state" }
        guard estados.count <= 1, estados.first?.value == ida.estado else { return nil }
        // Built again from what was checked; only the query is Google's. No fragment
        var direccion = "https://\(ida.host)\(ida.ruta)"
        if let texto {
            direccion += "?\(texto)"
        }
        guard direccion.count <= largoMaximo else { return nil }
        return URL(string: direccion)
    }
}
