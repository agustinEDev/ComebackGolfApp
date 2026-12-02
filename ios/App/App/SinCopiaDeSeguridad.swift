import Foundation

/**
 No backup of the app data, as on Android (`allowBackup="false"`): the session
 cookies, the WebView storage and the service worker cache must not leave the
 phone in an iCloud or computer backup, where they could be restored on another one.

 iOS backs up Documents and Library, except Library/Caches. The WebView creates
 its folders (Library/WebKit, Library/Cookies) the first time it runs, so every
 folder is marked again each time the app starts and leaves the foreground.
 */
enum SinCopiaDeSeguridad {

    static func marca() {
        let archivos = FileManager.default
        var carpetas = archivos.urls(for: .documentDirectory, in: .userDomainMask)
        for biblioteca in archivos.urls(for: .libraryDirectory, in: .userDomainMask) {
            let dentro = (try? archivos.contentsOfDirectory(
                at: biblioteca,
                includingPropertiesForKeys: [.isDirectoryKey]
            )) ?? []
            carpetas += dentro.filter { $0.lastPathComponent != "Caches" }
        }
        for carpeta in carpetas {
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
