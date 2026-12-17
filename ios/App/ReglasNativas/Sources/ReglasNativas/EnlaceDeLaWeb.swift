import Foundation

/**
 The links of the site the app opens (app 1.3, web ADR-020): a share (`/c/<ref>`) or an
 invite link (`/i/<token>`), as Universal Links of the site or of `app.comebackgolf.com`,
 the host «Abrir en la app» points at (iOS does not open the app from a link to the same
 domain as the page). The paths are the ones each host's apple-app-site-association
 claims.

 A link reaches the web app as the route of a tapped notification (`avisoTocado`), which
 it already follows (web `rutaDeUnAviso`, checked again there). Any app or page can open
 one of these links: at worst, a public page of Comeback Golf opens.
 */
public enum EnlaceDeLaWeb {

    /// The host of «Abrir en la app» (web `cloudflare/open-in-app-worker`)
    public static let hostParaAbrir = "app.comebackgolf.com"

    /// The pages the app opens
    private static let tipos: Set<String> = ["c", "i"]

    /// The longest token taken: longer than any of the web's
    private static let largoMaximoDelToken = 128

    /// The letters of a token: base64url and the dot of an invite link
    private static let letras = CharacterSet(
        charactersIn: "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789._-"
    )

    /**
     - Parameters:
       - url: the link iOS hands over (Universal Link, or the Smart App Banner's «Abrir»)
       - sitio: the site the app loads
     - Returns: `/c/<ref>` or `/i/<token>`, rebuilt from what was checked; nil for
       anything else. https only, no user, no port, the host written exactly as the
       site's or `hostParaAbrir`; the query and the fragment are dropped. A token is
       1 to 128 base64url letters or dots that does not start with a dot (no `.` nor
       `..`), and no %-escape gets through
     */
    public static func ruta(de url: URL?, sitio: Sitio?) -> String? {
        guard
            let url,
            let sitio,
            let partes = URLComponents(url: url, resolvingAgainstBaseURL: false),
            partes.scheme == "https",
            partes.user == nil,
            partes.password == nil,
            partes.port == nil,
            let host = partes.percentEncodedHost,
            host == sitio.host || host == hostParaAbrir
        else {
            return nil
        }
        let trozos = partes.percentEncodedPath.split(separator: "/", omittingEmptySubsequences: false)
        guard
            trozos.count == 3,
            trozos[0].isEmpty,
            tipos.contains(String(trozos[1])),
            esToken(trozos[2])
        else {
            return nil
        }
        return "/\(trozos[1])/\(trozos[2])"
    }

    private static func esToken(_ texto: Substring) -> Bool {
        guard
            !texto.isEmpty,
            texto.count <= largoMaximoDelToken,
            texto.first != "."
        else {
            return false
        }
        return texto.unicodeScalars.allSatisfy(letras.contains)
    }
}
