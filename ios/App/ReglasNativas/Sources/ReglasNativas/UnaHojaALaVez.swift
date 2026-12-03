/**
 One Apple sign-in sheet at a time, and each call answered once
 (docs/ios-apple-sign-in.md).

 - A new call while a sheet is open **replaces** it: the plugin cancels the old sheet
   and rejects its call. The web app keeps its button disabled while a call is pending,
   so a second call only comes from a page that no longer waits for the first one
   (remounted, or reloaded); refusing it would leave the button stuck behind a sheet
   that may never answer.
 - The new sheet is not shown in the same turn as the old one's cancel: it waits until
   the old one answers the cancel, or until the plugin's fallback gives up waiting
   (`cerro`, whichever comes first, once). A sheet replaced before it was shown is not
   cancelled (there is nothing to cancel), and the wait goes on for the shown one.
 - Only the open sheet's answer reaches its call, once: the answer of a replaced or
   already answered sheet is dropped.

 The plugin calls it on the main thread only.
 */
public struct UnaHojaALaVez<Hoja: AnyObject, Llamada> {

    /// What `empieza` asks of the plugin
    public struct Comienzo {
        /// The sheet replaced and its call, to reject; `mostrada`: it was shown, so it is
        /// cancelled
        public let sustituida: (hoja: Hoja, llamada: Llamada, mostrada: Bool)?
        /// Whether the new sheet is shown now (nothing is closing)
        public let arrancaYa: Bool
    }

    private var hoja: Hoja?
    private var llamada: Llamada?
    /// Whether the open sheet was shown
    private var mostrada = false
    /// The shown sheet that was cancelled and has not answered yet, with its call: both
    /// kept alive until then (the call holds the window the sheet hangs from, which the
    /// controller only holds weakly and may still need while it goes away)
    private var cerrando: (hoja: Hoja, llamada: Llamada)?

    public init() {}

    /// For the tests
    var abierta: Bool { hoja != nil }

    public mutating func empieza(_ nueva: Hoja, _ suya: Llamada) -> Comienzo {
        var sustituida: (hoja: Hoja, llamada: Llamada, mostrada: Bool)?
        if let vieja = hoja, let suyaVieja = llamada {
            sustituida = (vieja, suyaVieja, mostrada)
            if mostrada {
                cerrando = (vieja, suyaVieja)
            }
        }
        hoja = nueva
        llamada = suya
        mostrada = cerrando == nil
        return Comienzo(sustituida: sustituida, arrancaYa: mostrada)
    }

    /// - Returns: the call of this sheet if it is the open one, once; nil otherwise
    public mutating func termina(_ esta: Hoja) -> Llamada? {
        guard let hoja, hoja === esta, let suya = llamada else {
            return nil
        }
        self.hoja = nil
        llamada = nil
        mostrada = false
        return suya
    }

    /**
     The cancelled sheet answered, or the plugin stopped waiting for it.

     - Returns: the open sheet, to show now, once; nil if `esta` is not the one closing
     */
    public mutating func cerro(_ esta: Hoja) -> Hoja? {
        guard let vieja = cerrando?.hoja, vieja === esta else {
            return nil
        }
        cerrando = nil
        // While one is closing, the open sheet has not been shown (`empieza`)
        guard let hoja else {
            return nil
        }
        mostrada = true
        return hoja
    }
}
