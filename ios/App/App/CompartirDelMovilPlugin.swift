import Capacitor
import ReglasNativas
import UIKit

/**
 The system share sheet with the image of a share (app 1.3, web ADR-020), with the name
 the web app uses (`globalThis.Capacitor.Plugins.CompartirDelMovil`), as on Android:

 - `comparte({imagen?, mensaje, url})`: `imagen`, a PNG in base64 with no prefix (at most
   3 MB once decoded); `mensaje`, at most 1000 characters; `url`, exactly the link of a
   share of the site. Answers `{resultado: "compartido"}` or `{resultado: "cancelado"}`
   when the sheet closes. Anything else, a sheet already open or any failure: rejected
   with `fallo`, and the web app offers the link by hand (Compartir).

 The image goes to a folder of its own in the caches (never backed up), removed when the
 sheet closes. Nothing it handles is logged.
 */
@objc(CompartirDelMovilPlugin)
public class CompartirDelMovilPlugin: CAPPlugin, CAPBridgedPlugin {
    public let identifier = "CompartirDelMovilPlugin"
    public let jsName = "CompartirDelMovil"
    public let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "comparte", returnType: CAPPluginReturnPromise)
    ]

    /// A sheet is open: one at a time. Only touched on the main thread
    private var abierta = false

    @objc func comparte(_ call: CAPPluginCall) {
        guard let peticion = Compartir.peticion(
            imagen: call.options["imagen"],
            mensaje: call.options["mensaje"],
            url: call.options["url"],
            sitio: Sitio(bridge?.config.serverURL)
        ) else {
            Self.falla(call)
            return
        }
        DispatchQueue.main.async { [weak self] in
            guard let self, let vista = self.bridge?.viewController else {
                Self.falla(call)
                return
            }
            guard !self.abierta, vista.presentedViewController == nil else {
                Self.falla(call)
                return
            }
            var elementos: [Any] = [peticion.texto]
            var carpeta: URL?
            if let png = peticion.imagen {
                guard let fichero = Self.guarda(png) else {
                    Self.falla(call)
                    return
                }
                carpeta = fichero.deletingLastPathComponent()
                elementos.insert(fichero, at: 0)
            }
            let hoja = UIActivityViewController(activityItems: elementos, applicationActivities: nil)
            hoja.completionWithItemsHandler = { [weak self] _, completado, _, error in
                if let carpeta {
                    try? FileManager.default.removeItem(at: carpeta)
                }
                self?.abierta = false
                if error != nil {
                    Self.falla(call)
                } else {
                    call.resolve(["resultado": Compartir.resultado(completado: completado)])
                }
            }
            // On an iPad the sheet is a popover: anchored at the bottom centre, no arrow
            if let ancla = hoja.popoverPresentationController {
                ancla.sourceView = vista.view
                ancla.sourceRect = CGRect(x: vista.view.bounds.midX, y: vista.view.bounds.maxY, width: 0, height: 0)
                ancla.permittedArrowDirections = []
            }
            self.abierta = true
            vista.present(hoja, animated: true)
        }
    }

    private static func falla(_ call: CAPPluginCall) {
        call.reject("Nothing was shared", "fallo")
    }

    /// The PNG in a folder of its own under Caches/compartir, emptied first: one sheet at a time
    private static func guarda(_ png: Data) -> URL? {
        let gestor = FileManager.default
        guard let caches = gestor.urls(for: .cachesDirectory, in: .userDomainMask).first else {
            return nil
        }
        let raiz = caches.appendingPathComponent("compartir", isDirectory: true)
        // What a sheet the app never saw close left behind
        try? gestor.removeItem(at: raiz)
        let carpeta = raiz.appendingPathComponent(UUID().uuidString, isDirectory: true)
        let fichero = carpeta.appendingPathComponent("comebackgolf.png")
        do {
            try gestor.createDirectory(at: carpeta, withIntermediateDirectories: true)
            try png.write(to: fichero, options: .atomic)
            return fichero
        } catch {
            return nil
        }
    }
}
