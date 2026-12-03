/**
 One Apple sign-in sheet at a time, and each call answered once
 (docs/ios-apple-sign-in.md).

 - A new call while a sheet is open **replaces** it: the plugin cancels the old sheet
   and rejects its call. The web app keeps its button disabled while a call is pending,
   so a second call only comes from a page that no longer waits for the first one
   (remounted, or reloaded); refusing it would leave the button stuck behind a sheet
   that may never answer.
 - Only the open sheet's answer reaches its call, once: the answer of a replaced or
   already answered sheet is dropped.
 - A sheet still open after the app went to the background and came back is handed
   back, once, so the plugin can close it if it never answers. Only a real trip to the
   background counts: the sheet itself only makes the app inactive.

 The plugin calls it on the main thread only.
 */
public struct UnaHojaALaVez<Hoja: AnyObject, Llamada> {

    private var hoja: Hoja?
    private var llamada: Llamada?
    /// The sheet that was open when the app went to the background
    private weak var alFondoAbierta: Hoja?

    public init() {}

    public var abierta: Bool { hoja != nil }

    /// - Returns: the sheet it replaces and its call, to cancel and reject
    public mutating func empieza(_ nueva: Hoja, _ suya: Llamada) -> (hoja: Hoja, llamada: Llamada)? {
        let anterior = hoja.flatMap { vieja in llamada.map { (hoja: vieja, llamada: $0) } }
        hoja = nueva
        llamada = suya
        alFondoAbierta = nil
        return anterior
    }

    /// - Returns: the call of this sheet if it is the open one, once; nil otherwise
    public mutating func termina(_ esta: Hoja) -> Llamada? {
        guard let hoja, hoja === esta, let suya = llamada else {
            return nil
        }
        self.hoja = nil
        llamada = nil
        alFondoAbierta = nil
        return suya
    }

    /// The app went to the background
    public mutating func alFondo() {
        alFondoAbierta = hoja
    }

    /// - Returns: the sheet that was open when the app left and still is, once
    public mutating func alVolver() -> Hoja? {
        defer { alFondoAbierta = nil }
        guard let hoja, let marcada = alFondoAbierta, marcada === hoja else {
            return nil
        }
        return hoja
    }
}
