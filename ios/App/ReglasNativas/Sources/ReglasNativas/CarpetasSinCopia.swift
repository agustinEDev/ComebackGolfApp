import Foundation

/**
 The folders kept out of iCloud and computer backups (see SinCopiaDeSeguridad in
 the app): Documents and every folder of Library except Caches, which is never
 backed up. The WebView's folders are always in the list, even before WebKit
 creates them on the first launch: the app creates them first, so they are
 excluded before the session cookies are ever written.
 */
public enum CarpetasSinCopia {

    public static let delWebView = ["WebKit", "Cookies"]

    /**
     - Parameters:
       - biblioteca: Library
       - documentos: Documents
       - dentro: what is in Library now
     */
    public static func aMarcar(biblioteca: URL, documentos: URL, dentro: [URL]) -> [URL] {
        var carpetas = [documentos]
        var vistas = Set<String>()
        let delWebView = Self.delWebView.map { biblioteca.appendingPathComponent($0, isDirectory: true) }
        for carpeta in delWebView + dentro where carpeta.lastPathComponent != "Caches" {
            if vistas.insert(carpeta.lastPathComponent).inserted {
                carpetas.append(carpeta)
            }
        }
        return carpetas
    }
}
