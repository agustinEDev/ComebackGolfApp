import Foundation
import ReglasNativas

/**
 No backup of the app data, as on Android (`allowBackup="false"`): the session
 cookies, the WebView storage and the service worker cache must not leave the
 phone in an iCloud or computer backup, where they could be restored on another one.

 iOS backs up Documents and Library, except Library/Caches. The WebView's folders
 (Library/WebKit, Library/Cookies) are created and marked at launch, before the
 WebView exists; everything is marked again whenever a page finishes loading and
 when the app leaves the foreground, for any folder created since.
 */
enum SinCopiaDeSeguridad {

    static func marca() {
        let archivos = FileManager.default
        guard
            let biblioteca = archivos.urls(for: .libraryDirectory, in: .userDomainMask).first,
            let documentos = archivos.urls(for: .documentDirectory, in: .userDomainMask).first
        else {
            return
        }
        let dentro = (try? archivos.contentsOfDirectory(
            at: biblioteca,
            includingPropertiesForKeys: [.isDirectoryKey]
        )) ?? []
        for carpeta in CarpetasSinCopia.aMarcar(biblioteca: biblioteca, documentos: documentos, dentro: dentro) {
            // The WebView's folders may not exist yet on the first launch: created
            // here, they are excluded before WebKit writes the first cookie in them
            try? archivos.createDirectory(at: carpeta, withIntermediateDirectories: true)
            excluye(carpeta)
        }
    }

    private static func excluye(_ carpeta: URL) {
        var valores = URLResourceValues()
        valores.isExcludedFromBackup = true
        var marcada = carpeta
        try? marcada.setResourceValues(valores)
    }
}
