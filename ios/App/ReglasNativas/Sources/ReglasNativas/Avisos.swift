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
     path of the site: one leading `/` (`//` is another host for a router), no `\`
     (which browsers read as `/`), no control characters and at most 512 characters, as
     on Android. Anything else is dropped; the web app checks it again (`rutaDeUnAviso`)
     */
    public static func ruta(_ valor: Any?) -> String? {
        guard let ruta = valor as? String, ruta.utf16.count <= largoMaximoDeLaRuta,
              ruta.hasPrefix("/"), !ruta.hasPrefix("//"), !ruta.contains("\\"),
              !ruta.unicodeScalars.contains(where: { $0.value < 0x20 || $0.value == 0x7F }) else { return nil }
        return ruta
    }

    /// The longest route taken (in UTF-16 units, as on Android): longer than any path
    public static let largoMaximoDeLaRuta = 512

    /**
     The icon number the web app asks for, from 0 (none) to 99, as the bridge hands it
     over; nil for anything else. A Boolean is not a number, although it reaches the app
     as an NSNumber that would read as 1 or 0
     */
    public static func numero(_ valor: Any?) -> Int? {
        if let numero = valor as? NSNumber, CFGetTypeID(numero) == CFBooleanGetTypeID() {
            return nil
        }
        guard let entero = valor as? Int, (0...maximoDelNumero).contains(entero) else { return nil }
        return entero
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

/**
 The tap on a notification that may come before anyone listens: the one that opens a
 closed app arrives before the plugin loads. Kept (the last one) until it listens, then
 delivered once. Only used on the main thread
 */
public struct ToquesPendientes {
    private var pendiente: String?
    private var hayOyente = false

    public init() {}

    /// A tap: the route to deliver now, or nil if it is kept until someone listens
    public mutating func toca(_ ruta: String) -> String? {
        if hayOyente {
            return ruta
        }
        pendiente = ruta
        return nil
    }

    /// Someone listens from now on: the route kept for it, if any
    public mutating func escucha() -> String? {
        hayOyente = true
        defer { pendiente = nil }
        return pendiente
    }
}

/**
 The calls waiting for APNs to hand over the token: one registration for all of them,
 each with its own wait (Avisos.esperaDelToken), each answered once. Only used on the
 main thread
 */
public struct EsperaDelToken<Llamada: AnyObject> {
    private var esperando: [Llamada] = []

    public init() {}

    /// A call starts waiting: true if it is the first, and APNs must be asked
    public mutating func espera(_ llamada: Llamada) -> Bool {
        esperando.append(llamada)
        return esperando.count == 1
    }

    /// The wait of a call ran out: true if it was still waiting (it is rejected now)
    public mutating func caduca(_ llamada: Llamada) -> Bool {
        guard let posicion = esperando.firstIndex(where: { $0 === llamada }) else { return false }
        esperando.remove(at: posicion)
        return true
    }

    /// APNs answered (a token or a failure): every call waiting, in order, and no more
    public mutating func contesta() -> [Llamada] {
        defer { esperando = [] }
        return esperando
    }
}
