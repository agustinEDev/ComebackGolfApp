import Foundation

/**
 The origin of the site the app loads, as the WebView reports the origin of a
 frame (`WKSecurityOrigin`): what the bridge compares every message against
 before it reaches a plugin. Only http and https: the local error page
 (`capacitor://localhost`) never reaches native code.
 */
public struct Origen: Equatable {

    public let protocolo: String
    public let host: String
    /// 0 for the default port of the protocol, as `WKSecurityOrigin.port`
    public let puerto: Int

    public init?(_ servidor: URL?) {
        guard
            let servidor,
            let partes = URLComponents(url: servidor, resolvingAgainstBaseURL: false),
            let protocolo = partes.scheme,
            protocolo == "https" || protocolo == "http",
            partes.user == nil,
            partes.password == nil,
            let host = partes.host,
            !host.isEmpty
        else {
            return nil
        }
        let porDefecto = protocolo == "https" ? 443 : 80
        self.protocolo = protocolo
        self.host = host
        self.puerto = partes.port == nil || partes.port == porDefecto ? 0 : partes.port!
    }

    /**
     - Parameters:
       - protocolo: `WKSecurityOrigin.protocol`
       - host: `WKSecurityOrigin.host`
       - puerto: `WKSecurityOrigin.port`
     */
    public func es(protocolo: String, host: String, puerto: Int) -> Bool {
        return protocolo == self.protocolo && host == self.host && puerto == self.puerto
    }
}
