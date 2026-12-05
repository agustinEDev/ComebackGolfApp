import Capacitor
import ReglasNativas
import UIKit
import UserNotifications

/**
 Push notifications and the icon number (web ADR-018, API ADR-063), with the names the
 web app uses (`globalThis.Capacitor.Plugins.AvisosDelMovil`), as on Android:

 - `estado()`: `{permiso}`, `concedido`, `denegado` or `sin_preguntar`; never asks.
 - `pide()`: asks the system the first time and, granted, registers with APNs:
   `{permiso, token?, plataforma: "IOS", entorno?}`, the token in lowercase hex and the
   APNs environment that issued it (EntornoDeAPNs). Rejects if APNs fails or does not
   answer in 20 s.
 - `ponNumero({numero})`: the icon number, 0 to 99 (0 clears it).
 - `abreAjustes()`: the app's notification settings.
 - event `avisoTocado` `{ruta}`: a tapped notification (CentroDeAvisos), kept until the
   web app listens when the tap opened the app.

 APNs only, no Firebase on iOS. Nothing it handles is logged, and Capacitor's logging
 is off on iOS (`ios.loggingBehavior` = `none`).
 */
@objc(AvisosDelMovilPlugin)
public class AvisosDelMovilPlugin: CAPPlugin, CAPBridgedPlugin {
    public let identifier = "AvisosDelMovilPlugin"
    public let jsName = "AvisosDelMovil"
    public let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "estado", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "pide", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "ponNumero", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "abreAjustes", returnType: CAPPluginReturnPromise)
    ]

    /// The calls waiting for APNs. Only touched on the main thread
    private var esperando: [CAPPluginCall] = []

    override public func load() {
        // The AppDelegate posts what APNs answers, as Capacitor's own plugins expect
        NotificationCenter.default.addObserver(
            self,
            selector: #selector(registrado(_:)),
            name: .capacitorDidRegisterForRemoteNotifications,
            object: nil
        )
        NotificationCenter.default.addObserver(
            self,
            selector: #selector(noRegistrado(_:)),
            name: .capacitorDidFailToRegisterForRemoteNotifications,
            object: nil
        )
        CentroDeAvisos.compartido.alTocar = { [weak self] ruta in
            self?.notifyListeners(Avisos.eventoDelToque, data: ["ruta": ruta], retainUntilConsumed: true)
        }
    }

    @objc func estado(_ call: CAPPluginCall) {
        UNUserNotificationCenter.current().getNotificationSettings { ajustes in
            call.resolve(Self.respuesta(PermisoDeAvisos(ajustes.authorizationStatus)))
        }
    }

    @objc func pide(_ call: CAPPluginCall) {
        let centro = UNUserNotificationCenter.current()
        centro.getNotificationSettings { [weak self] ajustes in
            switch PermisoDeAvisos(ajustes.authorizationStatus) {
            case .sinPreguntar:
                centro.requestAuthorization(options: [.alert, .badge, .sound]) { concedido, error in
                    guard error == nil else {
                        call.reject("The permission could not be asked", "fallo")
                        return
                    }
                    if concedido {
                        self?.registra(call) ?? call.reject("The permission could not be asked", "fallo")
                    } else {
                        call.resolve(Self.respuesta(.denegado))
                    }
                }
            case .concedido:
                self?.registra(call) ?? call.reject("The permission could not be asked", "fallo")
            case .denegado:
                call.resolve(Self.respuesta(.denegado))
            }
        }
    }

    @objc func ponNumero(_ call: CAPPluginCall) {
        guard let numero = Avisos.numero(call.getInt("numero")) else {
            call.reject("numero must be an integer from 0 to \(Avisos.maximoDelNumero)")
            return
        }
        UNUserNotificationCenter.current().setBadgeCount(numero) { error in
            if error == nil {
                call.resolve()
            } else {
                call.reject("The icon number could not be set")
            }
        }
    }

    @objc func abreAjustes(_ call: CAPPluginCall) {
        DispatchQueue.main.async {
            guard let ajustes = URL(string: UIApplication.openNotificationSettingsURLString) else {
                call.reject("The settings could not be opened")
                return
            }
            UIApplication.shared.open(ajustes) { abiertos in
                if abiertos {
                    call.resolve()
                } else {
                    call.reject("The settings could not be opened")
                }
            }
        }
    }

    /// Asks APNs for the token: one request for every call waiting, each with its wait
    private func registra(_ call: CAPPluginCall) {
        DispatchQueue.main.async { [weak self] in
            guard let self else {
                call.reject("The permission could not be asked", "fallo")
                return
            }
            self.esperando.append(call)
            if self.esperando.count == 1 {
                UIApplication.shared.registerForRemoteNotifications()
            }
            DispatchQueue.main.asyncAfter(deadline: .now() + Avisos.esperaDelToken) { [weak self] in
                guard let self, let posicion = self.esperando.firstIndex(where: { $0 === call }) else { return }
                self.esperando.remove(at: posicion)
                call.reject("The push token did not arrive in time", "tiempo")
            }
        }
    }

    @objc private func registrado(_ aviso: Notification) {
        guard let token = aviso.object as? Data else {
            contestaATodos { $0.reject("No push token", "fallo") }
            return
        }
        var datos = Self.respuesta(.concedido)
        datos["token"] = Avisos.hex(token)
        datos["entorno"] = Self.entorno.rawValue
        contestaATodos { $0.resolve(datos) }
    }

    @objc private func noRegistrado(_ aviso: Notification) {
        contestaATodos { $0.reject("No push token", "fallo") }
    }

    private func contestaATodos(_ respuesta: @escaping (CAPPluginCall) -> Void) {
        DispatchQueue.main.async { [weak self] in
            guard let self else { return }
            let llamadas = self.esperando
            self.esperando = []
            llamadas.forEach(respuesta)
        }
    }

    /// The APNs environment of this build, from the profile it was signed with
    private static let entorno: EntornoDeAPNs = {
        #if targetEnvironment(simulator)
        let simulador = true
        #else
        let simulador = false
        #endif
        let perfil = Bundle.main.url(forResource: "embedded", withExtension: "mobileprovision")
            .flatMap { try? Data(contentsOf: $0) }
        return EntornoDeAPNs.de(perfil: perfil, simulador: simulador)
    }()

    private static func respuesta(_ permiso: PermisoDeAvisos) -> [String: Any] {
        ["permiso": permiso.rawValue, "plataforma": Avisos.plataforma]
    }
}

/**
 The delegate of the system's notification center, set by the AppDelegate before the
 app finishes launching, as Apple requires for the tap that opens a closed app to
 arrive. Capacitor's own router stays out of it (`ios.handleApplicationNotifications`
 is false in capacitor.config.json).

 - With the app open, a notification shows its banner, without sound (Avisos.enPrimerPlano).
 - A tap hands its `route` to the plugin, or keeps it until the plugin loads.
 */
final class CentroDeAvisos: NSObject, UNUserNotificationCenterDelegate {

    static let compartido = CentroDeAvisos()

    /// The route of a tap that came before the plugin. Only touched on the main thread
    private var pendiente: String?

    /// The plugin's way to the page; a tap kept until now goes through it at once
    var alTocar: ((String) -> Void)? {
        didSet {
            DispatchQueue.main.async { [weak self] in
                guard let self, let ruta = self.pendiente, let alTocar = self.alTocar else { return }
                self.pendiente = nil
                alTocar(ruta)
            }
        }
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        completionHandler(Avisos.enPrimerPlano)
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        let ruta = response.actionIdentifier == UNNotificationDefaultActionIdentifier
            ? Avisos.ruta(response.notification.request.content.userInfo["route"])
            : nil
        DispatchQueue.main.async { [weak self] in
            if let self, let ruta {
                if let alTocar = self.alTocar {
                    alTocar(ruta)
                } else {
                    self.pendiente = ruta
                }
            }
            completionHandler()
        }
    }
}
