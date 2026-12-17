import XCTest
@testable import ReglasNativas

/**
 The links of the site the iOS app opens (app 1.3, web ADR-020): a share (`/c/`) or an
 invite link (`/i/`) of www, or of app.comebackgolf.com (the host of «Abrir en la app»),
 handed to the web app as a route. The web app checks it again (`rutaDeUnAviso`).

   case | link                                              | route
   -----|---------------------------------------------------|---------------------------
   L1   | https://www.comebackgolf.com/c/<ref of 32>        | /c/<ref>
   L2   | https://www.comebackgolf.com/i/<22>.<22>          | /i/<token>
   L3   | the same on app.comebackgolf.com                  | the same route
   L4   | with a query or a fragment                        | the route without them
   L5   | one trailing slash                                | the route without it
   L6   | the host in capitals (hosts have no case)         | the route
   L7   | another host, http, any port (also :443), a user, | nil: the app stays where it
        | no site                                           | is (DECISIÓN: never to the
        |                                                   | browser, no loop with the
        |                                                   | Universal Link)
   L8   | another path, more segments, two slashes, a token | nil
        | of another shape or of the other page, %-escapes  |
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

    func testDropsTheQueryTheFragmentAndOneTrailingSlash() {
        XCTAssertEqual(ruta("https://www.comebackgolf.com/c/\(ref)?utm=x&next=//evil#y"), "/c/\(ref)")
        XCTAssertEqual(ruta("https://www.comebackgolf.com/c/\(ref)/"), "/c/\(ref)")
        XCTAssertEqual(ruta("https://app.comebackgolf.com/i/\(token)/?x=1"), "/i/\(token)")
    }

    func testTheHostHasNoCase() {
        XCTAssertEqual(ruta("https://WWW.ComebackGolf.COM/c/\(ref)"), "/c/\(ref)")
        XCTAssertEqual(ruta("https://App.ComebackGolf.com/i/\(token)"), "/i/\(token)")
    }

    func testOnlyTheSiteOverHttpsWithNoUserNorPort() {
        for texto in [
            "https://comebackgolf.com/c/\(ref)",
            "https://api.comebackgolf.com/c/\(ref)",
            "https://evil.example/c/\(ref)",
            "https://www.comebackgolf.com.evil.example/c/\(ref)",
            "http://www.comebackgolf.com/c/\(ref)",
            "https://www.comebackgolf.com:8443/c/\(ref)",
            "https://www.comebackgolf.com:443/c/\(ref)",
            "https://app.comebackgolf.com:443/c/\(ref)",
            "https://u@www.comebackgolf.com/c/\(ref)",
            "https://u:p@app.comebackgolf.com/c/\(ref)",
            "comebackgolf://c/\(ref)"
        ] {
            XCTAssertNil(ruta(texto), texto)
        }
        XCTAssertNil(EnlaceDeLaWeb.ruta(de: nil, sitio: sitio))
        XCTAssertNil(EnlaceDeLaWeb.ruta(de: URL(string: "https://www.comebackgolf.com/c/\(ref)"), sitio: nil))
    }

    func testOnlyTheExactShapeOfEachPage() {
        let otraRef = String(ref.dropLast())
        for camino in [
            "/", "/c/", "/i/", "/c", "/dashboard", "/x/\(ref)", "/C/\(ref)",
            "/c/\(ref)//", "/c/\(ref)/x", "//c/\(ref)", "/c//\(ref)",
            "/c/\(otraRef)", "/c/\(ref)a", "/c/\(token)", "/i/\(ref)",
            "/i/\(token.dropLast())", "/i/\(token)a", "/i/\(token.replacingOccurrences(of: ".", with: "_"))",
            "/c/\(otraRef)%2e", "/c/\(otraRef)!", "/auth/google/app-callback"
        ] {
            XCTAssertNil(ruta("https://www.comebackgolf.com\(camino)"), camino)
        }
    }

    func testTheShapesAreTheWebs() {
        // The web: `CompartidoToken.js` and `InviteLinkToken.js` (also the Worker's)
        XCTAssertEqual(EnlaceDeLaWeb.formaDelCompartido, "[A-Za-z0-9_-]{32}")
        XCTAssertEqual(EnlaceDeLaWeb.formaDeLaInvitacion, "[A-Za-z0-9_-]{22}\\.[A-Za-z0-9_-]{22}")
    }
}
