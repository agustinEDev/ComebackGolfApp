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

 The image goes to a folder of its own in the caches (never backed up), written off the
 main thread and removed when the sheet closes (not when an extension is cancelled inside
 it: the sheet is still open), and at start. Answered once. Nothing it handles is logged.
 */
@objc(CompartirDelMovilPlugin)
public class CompartirDelMovilPlugin: CAPPlugin, CAPBridgedPlugin {
    public let identifier = "CompartirDelMovilPlugin"
    public let jsName = "CompartirDelMovil"
    public let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "comparte", returnType: CAPPluginReturnPromise)
    ]

    /// A sheet is open or being prepared: one at a time. Only touched on the main thread
    private var abierta = false

    /// What an earlier share left, if the app was closed with a sheet open
    override public func load() {
        if let raiz = Self.raiz() {
            try? FileManager.default.removeItem(at: raiz)
        }
    }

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
            // A view with no window presents nothing, and the sheet would never close
            guard !self.abierta, vista.presentedViewController == nil, vista.viewIfLoaded?.window != nil else {
                Self.falla(call)
                return
            }
            self.abierta = true
            // The file is written off the main thread; the sheet is shown on it
            DispatchQueue.global(qos: .userInitiated).async {
                let fichero = peticion.imagen.flatMap(Self.guarda)
                DispatchQueue.main.async { [weak self] in
                    self?.muestra(peticion, fichero: fichero, en: vista, call: call)
                }
            }
        }
    }

    private func muestra(_ peticion: LoQueSeComparte, fichero: URL?, en vista: UIViewController, call: CAPPluginCall) {
        let carpeta = fichero?.deletingLastPathComponent()
        let cierra = { [weak self] in
            if let carpeta {
                try? FileManager.default.removeItem(at: carpeta)
            }
            self?.abierta = false
        }
        guard
            peticion.imagen == nil || fichero != nil,
            vista.presentedViewController == nil,
            vista.viewIfLoaded?.window != nil
        else {
            cierra()
            Self.falla(call)
            return
        }
        let elementos: [Any] = (fichero.map { [$0] } ?? []) + [peticion.texto]
        let hoja = UIActivityViewController(activityItems: elementos, applicationActivities: nil)
        // Whoever closes it first, the person or the time limit, answers; once
        let unaVez = UnaSolaVez()
        var plazo: DispatchWorkItem?
        let termina = { [weak hoja] (resultado: String?) in
            guard unaVez.primera() else {
                return
            }
            plazo?.cancel()
            hoja?.completionWithItemsHandler = nil
            cierra()
            if let resultado {
                call.resolve(["resultado": resultado])
            } else {
                Self.falla(call)
            }
        }
        hoja.completionWithItemsHandler = { actividad, completado, _, error in
            // An extension cancelled inside the sheet leaves it open: wait for it to close
            guard Compartir.seCerro(actividad: actividad?.rawValue, completado: completado) else {
                return
            }
            termina(error == nil ? Compartir.resultado(completado: completado) : nil)
        }
        // Still open at the limit: closed by the app, with whatever an extension shows on
        // top of it, before the web app gives up (Compartir.plazoDeLaHoja)
        let alPlazo = DispatchWorkItem { [weak hoja] in
            termina(Compartir.resultado(completado: false))
            hoja?.presentingViewController?.dismiss(animated: true)
        }
        plazo = alPlazo
        DispatchQueue.main.asyncAfter(deadline: .now() + Compartir.plazoDeLaHoja, execute: alPlazo)
        // On an iPad the sheet is a popover: anchored at the bottom centre, no arrow
        if let ancla = hoja.popoverPresentationController {
            ancla.sourceView = vista.view
            ancla.sourceRect = CGRect(x: vista.view.bounds.midX, y: vista.view.bounds.maxY, width: 0, height: 0)
            ancla.permittedArrowDirections = []
        }
        vista.present(hoja, animated: true)
    }

    private static func falla(_ call: CAPPluginCall) {
        call.reject("Nothing was shared", "fallo")
    }

    private static func raiz() -> URL? {
        FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first?
            .appendingPathComponent("compartir", isDirectory: true)
    }

    /// The PNG in a folder of its own under Caches/compartir, emptied first: one sheet at a time
    private static func guarda(_ png: Data) -> URL? {
        guard let raiz = raiz() else {
            return nil
        }
        let gestor = FileManager.default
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
