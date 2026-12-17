import Foundation

/// What the share sheet shares: the image of a share, if any, and «message link»
public struct LoQueSeComparte: Equatable {
    public let imagen: Data?
    public let texto: String
}

/**
 The rules of `CompartirDelMovil` (app 1.3, web ADR-020): the web app's contract
 (`comparte({imagen?, mensaje, url})` → `{resultado}`), and what it takes from the page.

 Only the link of a share of the site, a message of at most 1000 characters and, if
 any, a PNG of at most 3 MB: anything else is refused, and the web app offers the link
 by hand. Plain values, so `swift test` checks them on the Mac.
 */
public enum Compartir {

    /**
     How long the sheet may stay open: past it, the app closes it and answers `cancelado`,
     before the web app gives up at 60 s (`ESPERA_MAXIMA_MS`) and says it failed. The
     owner's decision (17 Dec 2026): «si en 60 segundos no lo consigue, que se cierre y
     listo»
     */
    public static let plazoDeLaHoja: TimeInterval = 55

    /// The longest message taken (the web app's are far shorter)
    public static let largoMaximoDelMensaje = 1000

    /// The largest image taken, once decoded (the web app's limit too)
    public static let topeDeLaImagen = 3 * 1024 * 1024

    /// The longest base64 that can decode to `topeDeLaImagen`: checked before decoding
    static let largoMaximoEnBase64 = (topeDeLaImagen + 2) / 3 * 4

    /// The first bytes of every PNG
    static let firmaPNG = Data([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A])

    /// A share's reference: the web's `CompartidoToken.js` (and EnlaceDeLaWeb)
    private static let referencia = try! Regex(EnlaceDeLaWeb.formaDelCompartido)

    /**
     - Parameters:
       - imagen: the PNG in base64 with no prefix, or nothing
       - mensaje: the text, without the link
       - url: the link of the share: exactly `https://<site>/c/<reference>`
       - sitio: the site the app loads
     - Returns: what to share, or nil if anything is not what the web app sends
     */
    public static func peticion(imagen: Any?, mensaje: Any?, url: Any?, sitio: Sitio?) -> LoQueSeComparte? {
        guard
            let sitio,
            let enlace = enlaceDeUnCompartido(url, sitio: sitio),
            let mensaje = mensaje as? String,
            !mensaje.isEmpty,
            mensaje.unicodeScalars.count <= largoMaximoDelMensaje
        else {
            return nil
        }
        // With the link rebuilt from what was checked, never the text received
        let texto = "\(mensaje) \(enlace)"
        if imagen == nil || imagen is NSNull {
            return LoQueSeComparte(imagen: nil, texto: texto)
        }
        guard
            let enBase64 = imagen as? String,
            enBase64.utf8.count <= largoMaximoEnBase64,
            let png = Data(base64Encoded: enBase64),
            png.count <= topeDeLaImagen,
            png.starts(with: firmaPNG)
        else {
            return nil
        }
        return LoQueSeComparte(imagen: png, texto: texto)
    }

    /**
     Whether the sheet is gone: closed, or done through an activity. An activity cancelled
     inside the sheet (an extension the person backed out of) leaves it open
     */
    public static func seCerro(actividad: String?, completado: Bool) -> Bool {
        actividad == nil || completado
    }

    /// What the web app is answered when the sheet closes
    public static func resultado(completado: Bool) -> String {
        completado ? "compartido" : "cancelado"
    }

    /**
     The link of a share of the site, rebuilt: the site's own check (`Sitio.esSuya`: https,
     no user, no port) with the host in any case, as `EnlaceDeLaWeb`; no query, no
     fragment, and the path exactly `/c/<reference>`
     */
    private static func enlaceDeUnCompartido(_ url: Any?, sitio: Sitio) -> String? {
        guard
            let url = url as? String,
            var partes = URLComponents(string: url),
            partes.percentEncodedHost?.lowercased() == sitio.host,
            partes.percentEncodedQuery == nil,
            partes.percentEncodedFragment == nil
        else {
            return nil
        }
        partes.percentEncodedHost = sitio.host
        let prefijo = "/c/"
        let camino = partes.percentEncodedPath
        guard
            sitio.esSuya(partes),
            camino.hasPrefix(prefijo),
            (try? referencia.wholeMatch(in: camino.dropFirst(prefijo.count))) != nil
        else {
            return nil
        }
        return "https://\(sitio.host)\(camino)"
    }
}

/**
 True the first time only: a share is answered once, whoever closes the sheet first (the
 person, or the time limit). Used on the main thread only.
 */
public final class UnaSolaVez {
    private var hecha = false

    public init() {}

    public func primera() -> Bool {
        if hecha {
            return false
        }
        hecha = true
        return true
    }
}

