import Foundation
import UserNotifications

/**
 The rules of the `AvisosDelMovil` plugin (web ADR-018, API ADR-063): what it answers
 the web app, and what it takes from a notification. Plain values, so `swift test`
 checks them on the Mac.
 */
public enum Avisos {

    /// The name of the event the web app listens to when a notification is tapped
    public static let eventoDelToque = "avisoTocado"

    /// The platform the API stores with the token
    public static let plataforma = "IOS"

    /// The highest icon number the API sends
    public static let maximoDelNumero = 99

    /// How long `pide` waits for APNs to hand over the token before it fails
    public static let esperaDelToken: TimeInterval = 20

    /**
     A notification that arrives with the app open shows its banner, keeps its number
     and stays in the list, without sound: the person is already looking at the app
     */
    public static let enPrimerPlano: UNNotificationPresentationOptions = [.banner, .badge, .list]

    /// The APNs device token as the API stores it: lowercase hexadecimal
    public static func hex(_ token: Data) -> String {
        token.map { String(format: "%02x", $0) }.joined()
    }

    /**
     The screen a tapped notification opens: the `route` at the root of the payload, a
     string that starts with `/`. Anything else is dropped; the web app checks it again
     (`rutaDeUnAviso`)
     */
    public static func ruta(_ valor: Any?) -> String? {
        guard let ruta = valor as? String, ruta.hasPrefix("/") else { return nil }
        return ruta
    }

    /// The icon number the web app asks for, from 0 (none) to 99; nil for anything else
    public static func numero(_ valor: Int?) -> Int? {
        guard let valor, (0...maximoDelNumero).contains(valor) else { return nil }
        return valor
    }
}

/// The system permission, as the web app reads it
public enum PermisoDeAvisos: String {
    case concedido
    case denegado
    case sinPreguntar = "sin_preguntar"

    /**
     Provisional counts as granted (notifications arrive, quietly). Anything this code
     does not know is denied: the web app then points to Settings, and never prompts
     */
    public init(_ estado: UNAuthorizationStatus) {
        switch estado {
        case .notDetermined: self = .sinPreguntar
        case .authorized, .provisional: self = .concedido
        default: self = .denegado
        }
    }
}

/**
 The APNs environment that issued the token, which the API needs to send to it.

 Xcode signs a build with the `aps-environment` of its provisioning profile:
 `development` for a build run from Xcode, `production` once exported for TestFlight or
 the App Store. A build from the App Store or TestFlight carries no
 `embedded.mobileprovision`; a development or ad hoc build carries the one it was signed
 with, and its `aps-environment` says which. The simulator only talks to the sandbox.
 */
public enum EntornoDeAPNs: String {
    case produccion = "production"
    case pruebas = "sandbox"

    /**
     - Parameters:
       - perfil: the bytes of `embedded.mobileprovision`, nil when the app has none
       - simulador: whether the app runs in the simulator
     */
    public static func de(perfil: Data?, simulador: Bool) -> EntornoDeAPNs {
        if simulador {
            return .pruebas
        }
        guard let perfil else {
            return .produccion
        }
        // A signed (CMS) container with the profile's plist inside, in plain text
        let texto = String(decoding: perfil, as: UTF8.self)
        let patron = #"<key>aps-environment</key>\s*<string>([^<]*)</string>"#
        guard let rango = texto.range(of: patron, options: .regularExpression) else {
            return .pruebas
        }
        return texto[rango].contains("<string>production</string>") ? .produccion : .pruebas
    }
}
