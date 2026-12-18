import Foundation

/**
 The links of the site the app opens (app 1.3, web ADR-021): a share (`/c/<ref>`) or an
 invite link (`/i/<token>`), as Universal Links of the site or of `app.comebackgolf.com`,
 the host «Abrir en la app» points at (iOS does not open the app from a link to the same
 domain as the page). The paths are the ones each host's apple-app-site-association
 claims.

 A link reaches the web app as the route of a tapped notification (`avisoTocado`), which
 it already follows (web `rutaDeUnAviso`, checked again there). Any app or page can open
 one of these links: at worst, a public page of Comeback Golf opens.

 A claimed link this rule refuses leaves the app where it is (DECISIÓN, 17 Dec 2026):
 sending it to the browser could loop with the Universal Link.
 */
public enum EnlaceDeLaWeb {

    /// The host of «Abrir en la app» (web `cloudflare/open-in-app-worker`)
    static let hostParaAbrir = "app.comebackgolf.com"

    /// A share's reference: the web's `CompartidoToken.js` (and the Worker's)
    static let formaDelCompartido = "[A-Za-z0-9_-]{32}"

    /// An invite link's token: the web's `InviteLinkToken.js` (and the Worker's)
    static let formaDeLaInvitacion = "[A-Za-z0-9_-]{22}\\.[A-Za-z0-9_-]{22}"

    private static let formas: [Substring: Regex<AnyRegexOutput>] = [
        "c": try! Regex(formaDelCompartido),
        "i": try! Regex(formaDeLaInvitacion)
    ]

    /**
     - Parameters:
       - url: the link iOS hands over (Universal Link, or the Smart App Banner's «Abrir»)
       - sitio: the site the app loads
     - Returns: `/c/<ref>` or `/i/<token>`, rebuilt from what was checked; nil for
       anything else. The site's own check (`Sitio.esSuya`: https, no user, no port, not
       even `:443`) on the site's host or `hostParaAbrir`, either in any case (hosts have
       none); one trailing slash, the query and the fragment are dropped; the token has
       the exact shape of its page, as on the web
     */
    public static func ruta(de url: URL?, sitio: Sitio?) -> String? {
        guard
            let url,
            let sitio,
            var partes = URLComponents(url: url, resolvingAgainstBaseURL: false),
            let host = partes.percentEncodedHost?.lowercased(),
            host == sitio.host || host == hostParaAbrir
        else {
            return nil
        }
        // The site's check, on the site's host: the same for app.comebackgolf.com
        partes.percentEncodedHost = sitio.host
        guard sitio.esSuya(partes) else {
            return nil
        }
        var camino = partes.percentEncodedPath
        if camino.hasSuffix("/") {
            camino.removeLast()
        }
        let trozos = camino.split(separator: "/", omittingEmptySubsequences: false)
        guard
            trozos.count == 3,
            trozos[0].isEmpty,
            let forma = formas[trozos[1]],
            (try? forma.wholeMatch(in: trozos[2])) != nil
        else {
            return nil
        }
        return "/\(trozos[1])/\(trozos[2])"
    }
}
