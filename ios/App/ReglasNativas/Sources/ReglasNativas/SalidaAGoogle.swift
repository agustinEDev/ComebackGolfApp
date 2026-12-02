import Foundation

/**
 How long a trip to Google is waited for: as long as the web app keeps the secrets
 of that sign-in. A return that comes later is dropped, as on Android.
 */
public enum SalidaAGoogle {

    public static let vida: TimeInterval = 10 * 60

    /// - Returns: false once the life is over, or if the clock went backwards
    public static func sigueViva(desde salida: Date, ahora: Date) -> Bool {
        let hace = ahora.timeIntervalSince(salida)
        return hace >= 0 && hace <= vida
    }
}
