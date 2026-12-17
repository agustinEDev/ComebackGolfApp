import XCTest
@testable import ReglasNativas

/**
 The links of the site the iOS app opens (app 1.3, web ADR-020): a share (`/c/`) or an
 invite link (`/i/`) of www, or of app.comebackgolf.com (the host of «Abrir en la app»),
 handed to the web app as a route. The web app checks it again (`rutaDeUnAviso`).

   case | link                                              | route
   -----|---------------------------------------------------|---------------------------
   L1   | https://www.comebackgolf.com/c/<ref>              | /c/<ref>
   L2   | https://www.comebackgolf.com/i/<token>            | /i/<token>
   L3   | the same on app.comebackgolf.com                  | the same route
   L4   | with a query or a fragment                        | the route without them
   L5   | another host, http, a port, a user, no site       | nil
   L6   | another path, more segments, a trailing slash,    | nil
        | an empty token, `.` or `..`, %-escapes, 129 chars |
 */
final class EnlaceDeLaWebTests: XCTestCase {

    private let sitio = Sitio(URL(string: "https://www.comebackgolf.com"))
    private let ref = "AbCdEfGhIjKlMnOpQrStUvWxYz012-_9"
    private let token = "AbCdEfGhIjKlMnOpQrSt-_.AbCdEfGhIjKlMnOpQrSt-_"

    private func ruta(_ texto: String) -> String? {
        EnlaceDeLaWeb.ruta(de: URL(string: texto), sitio: sitio)
    }

    func testAShareAndAnInviteLinkOfWww() {
        XCTAssertEqual(ruta("https://www.comebackgolf.com/c/\(ref)"), "/c/\(ref)")
        XCTAssertEqual(ruta("https://www.comebackgolf.com/i/\(token)"), "/i/\(token)")
    }

    func testTheSameOnTheHostOfOpenInTheApp() {
        XCTAssertEqual(EnlaceDeLaWeb.hostParaAbrir, "app.comebackgolf.com")
        XCTAssertEqual(ruta("https://app.comebackgolf.com/c/\(ref)"), "/c/\(ref)")
        XCTAssertEqual(ruta("https://app.comebackgolf.com/i/\(token)"), "/i/\(token)")
    }

    func testDropsTheQueryAndTheFragment() {
        XCTAssertEqual(ruta("https://www.comebackgolf.com/c/\(ref)?utm=x&next=//evil#y"), "/c/\(ref)")
    }

    func testOnlyTheSiteOverHttpsWithNoUserNorPort() {
        for texto in [
            "https://comebackgolf.com/c/\(ref)",
            "https://api.comebackgolf.com/c/\(ref)",
            "https://evil.example/c/\(ref)",
            "https://www.comebackgolf.com.evil.example/c/\(ref)",
            "https://WWW.COMEBACKGOLF.COM/c/\(ref)",
            "http://www.comebackgolf.com/c/\(ref)",
            "https://www.comebackgolf.com:8443/c/\(ref)",
            "https://u@www.comebackgolf.com/c/\(ref)",
            "https://u:p@app.comebackgolf.com/c/\(ref)",
            "comebackgolf://c/\(ref)"
        ] {
            XCTAssertNil(ruta(texto), texto)
        }
        XCTAssertNil(EnlaceDeLaWeb.ruta(de: nil, sitio: sitio))
        XCTAssertNil(EnlaceDeLaWeb.ruta(de: URL(string: "https://www.comebackgolf.com/c/\(ref)"), sitio: nil))
    }

    func testOnlyASharePathOrAnInvitePath() {
        for camino in [
            "/", "/c/", "/i/", "/c", "/dashboard", "/x/\(ref)", "/C/\(ref)",
            "/c/\(ref)/", "/c/\(ref)/x", "//c/\(ref)", "/c//\(ref)",
            "/c/.", "/c/..", "/c/.x", "/c/%2e%2e", "/c/a%2Fb", "/c/a%5Cb",
            "/auth/google/app-callback", "/c/" + String(repeating: "a", count: 129)
        ] {
            XCTAssertNil(ruta("https://www.comebackgolf.com\(camino)"), camino)
        }
        XCTAssertEqual(
            ruta("https://www.comebackgolf.com/c/" + String(repeating: "a", count: 128)),
            "/c/" + String(repeating: "a", count: 128)
        )
        XCTAssertEqual(ruta("https://www.comebackgolf.com/i/-a.b_c"), "/i/-a.b_c")
    }
}
