import Foundation

/**
 The site the app loads (`server.url` of the Capacitor configuration): an https
 origin with no user, no path and the default port.

 Everything the native code accepts from outside is compared against it, written
 exactly as it is: no lower-casing, no other ways of writing the same host.
 */
public struct Sitio: Equatable {

    public let host: String

    /**
     - Parameter servidor: `server.url`
     - Returns: nil when it is not an https origin with the default port. Google's
       return is matched by host and path alone (`ASWebAuthenticationSession`
       takes no port), so a development server on another port is not a site here
     */
    public init?(_ servidor: URL?) {
        guard
            let servidor,
            let partes = URLComponents(url: servidor, resolvingAgainstBaseURL: false),
            partes.scheme == "https",
            partes.user == nil,
            partes.password == nil,
            partes.port == nil,
            let host = partes.percentEncodedHost,
            !host.isEmpty,
            partes.percentEncodedPath.isEmpty || partes.percentEncodedPath == "/",
            partes.percentEncodedQuery == nil,
            partes.fragment == nil
        else {
            return nil
        }
        self.host = host
    }

    /// An https address of this site with no user and the default port.
    func esSuya(_ partes: URLComponents) -> Bool {
        return partes.scheme == "https" &&
            partes.user == nil &&
            partes.password == nil &&
            partes.port == nil &&
            partes.percentEncodedHost == host
    }
}
