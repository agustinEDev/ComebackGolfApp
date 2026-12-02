import XCTest
@testable import ReglasNativas

private let sitio = Sitio(URL(string: "https://www.comebackgolf.com"))!

/// A trip to Google as the web page writes it
private func google(
    vuelta: String = "https://www.comebackgolf.com/auth/google/callback",
    estado: String? = "a1b2c3",
    base: String = "https://accounts.google.com/o/oauth2/v2/auth"
) -> URL {
    var partes = URLComponents(string: base)!
    var elementos = [
        URLQueryItem(name: "client_id", value: "123.apps.googleusercontent.com"),
        URLQueryItem(name: "redirect_uri", value: vuelta),
        URLQueryItem(name: "response_type", value: "code"),
        URLQueryItem(name: "code_challenge", value: "abc-_123"),
        URLQueryItem(name: "code_challenge_method", value: "S256")
    ]
    if let estado {
        elementos.append(URLQueryItem(name: "state", value: estado))
    }
    partes.queryItems = elementos
    return partes.url!
}

final class SitioTests: XCTestCase {

    func testTakesAnHttpsOriginWithTheDefaultPort() {
        XCTAssertEqual(sitio.host, "www.comebackgolf.com")
        XCTAssertNotNil(Sitio(URL(string: "https://www.comebackgolf.com/")))
    }

    func testRefusesAnythingThatIsNotAnHttpsOrigin() {
        for texto in [
            "http://www.comebackgolf.com",
            "https://www.comebackgolf.com:8443",
            "https://user@www.comebackgolf.com",
            "https://www.comebackgolf.com/start",
            "https://www.comebackgolf.com/?a=b",
            "capacitor://localhost"
        ] {
            XCTAssertNil(Sitio(URL(string: texto)), texto)
        }
        XCTAssertNil(Sitio(nil))
    }
}

final class OrigenTests: XCTestCase {

    private let origen = Origen(URL(string: "https://www.comebackgolf.com"))!

    func testOnlyTheMainFrameOfTheSiteReachesTheBridge() {
        XCTAssertTrue(origen.es(protocolo: "https", host: "www.comebackgolf.com", puerto: 0))
        XCTAssertFalse(origen.es(protocolo: "http", host: "www.comebackgolf.com", puerto: 0))
        XCTAssertFalse(origen.es(protocolo: "https", host: "comebackgolf.com", puerto: 0))
        XCTAssertFalse(origen.es(protocolo: "https", host: "www.comebackgolf.com.evil.com", puerto: 0))
        XCTAssertFalse(origen.es(protocolo: "https", host: "www.comebackgolf.com", puerto: 8443))
        XCTAssertFalse(origen.es(protocolo: "capacitor", host: "localhost", puerto: 0))
        XCTAssertFalse(origen.es(protocolo: "", host: "", puerto: 0))
    }

    func testTheDefaultPortWrittenOutIsTheDefaultPort() {
        let escrito = Origen(URL(string: "https://www.comebackgolf.com:443"))!
        XCTAssertTrue(escrito.es(protocolo: "https", host: "www.comebackgolf.com", puerto: 0))
    }

    func testADevelopmentServerKeepsItsPort() {
        let local = Origen(URL(string: "http://192.168.1.20:5173"))!
        XCTAssertTrue(local.es(protocolo: "http", host: "192.168.1.20", puerto: 5173))
        XCTAssertFalse(local.es(protocolo: "http", host: "192.168.1.20", puerto: 0))
    }

    func testNoOriginWithoutASchemeAndAHost() {
        XCTAssertNil(Origen(nil))
        XCTAssertNil(Origen(URL(string: "https://user@www.comebackgolf.com")))
        XCTAssertNil(Origen(URL(string: "file:///tmp/x")))
        XCTAssertNil(Origen(URL(string: "capacitor://localhost")))
    }
}

final class IdaAGoogleTests: XCTestCase {

    func testTakesGooglesSignInBackToTheWebsReturn() {
        let ida = IdaAGoogle.de(google(), sitio: sitio)
        XCTAssertEqual(ida, IdaAGoogle(host: "www.comebackgolf.com", ruta: "/auth/google/callback", estado: "a1b2c3"))
    }

    func testTakesTheAppsReturnToo() {
        let ida = IdaAGoogle.de(google(vuelta: "https://www.comebackgolf.com/auth/google/app-callback"), sitio: sitio)
        XCTAssertEqual(ida?.ruta, "/auth/google/app-callback")
    }

    func testATripWithNoStateIsStillOne() {
        XCTAssertEqual(IdaAGoogle.de(google(estado: nil), sitio: sitio)?.estado, .some(nil))
    }

    func testLeavesEverythingElseToCapacitor() {
        let casos: [String: URL] = [
            "http": google(base: "http://accounts.google.com/o/oauth2/v2/auth"),
            "port": google(base: "https://accounts.google.com:443/o/oauth2/v2/auth"),
            "user": google(base: "https://x@accounts.google.com/o/oauth2/v2/auth"),
            "look-alike": google(base: "https://accounts.google.com.evil.com/o/oauth2/v2/auth"),
            "other path": google(base: "https://accounts.google.com/ServiceLogin"),
            "other site's return": google(vuelta: "https://evil.com/auth/google/callback"),
            "return over http": google(vuelta: "http://www.comebackgolf.com/auth/google/callback"),
            "return with port": google(vuelta: "https://www.comebackgolf.com:444/auth/google/callback"),
            "return with user": google(vuelta: "https://a@www.comebackgolf.com/auth/google/callback"),
            "another path": google(vuelta: "https://www.comebackgolf.com/start"),
            "a longer path": google(vuelta: "https://www.comebackgolf.com/auth/google/callback/x"),
            "return with query": google(vuelta: "https://www.comebackgolf.com/auth/google/callback?x=1"),
            "return with fragment": google(vuelta: "https://www.comebackgolf.com/auth/google/callback#x")
        ]
        for (caso, url) in casos {
            XCTAssertNil(IdaAGoogle.de(url, sitio: sitio), caso)
        }
    }

    func testARepeatedReturnOrStateIsNoTrip() {
        let base = google().absoluteString
        XCTAssertNil(IdaAGoogle.de(URL(string: base + "&redirect_uri=https%3A%2F%2Fevil.com%2F")!, sitio: sitio))
        XCTAssertNil(IdaAGoogle.de(URL(string: base + "&state=otro")!, sitio: sitio))
        XCTAssertNil(IdaAGoogle.de(URL(string: "https://accounts.google.com/o/oauth2/v2/auth?state=x")!, sitio: sitio))
    }
}

final class VueltaDeGoogleTests: XCTestCase {

    private let ida = IdaAGoogle(host: "www.comebackgolf.com", ruta: "/auth/google/callback", estado: "a1b2c3")

    private func vuelta(_ texto: String) -> URL? {
        return VueltaDeGoogle.direccion(de: URL(string: texto)!, para: ida)
    }

    func testLoadsTheReturnOfThisTripRebuilt() {
        XCTAssertEqual(
            vuelta("https://www.comebackgolf.com/auth/google/callback?state=a1b2c3&code=4%2F0Ab_c-d.e~f&scope=email%20openid")?.absoluteString,
            "https://www.comebackgolf.com/auth/google/callback?state=a1b2c3&code=4%2F0Ab_c-d.e~f&scope=email%20openid"
        )
        // An error from Google is a return too: the web page says what happened
        XCTAssertNotNil(vuelta("https://www.comebackgolf.com/auth/google/callback?error=access_denied&state=a1b2c3"))
    }

    func testDropsTheFragment() {
        XCTAssertEqual(
            vuelta("https://www.comebackgolf.com/auth/google/callback?state=a1b2c3&code=x#y")?.absoluteString,
            "https://www.comebackgolf.com/auth/google/callback?state=a1b2c3&code=x"
        )
    }

    func testRefusesAnythingElse() {
        for texto in [
            "http://www.comebackgolf.com/auth/google/callback?state=a1b2c3",
            "https://evil.com/auth/google/callback?state=a1b2c3",
            "https://www.comebackgolf.com:444/auth/google/callback?state=a1b2c3",
            "https://a@www.comebackgolf.com/auth/google/callback?state=a1b2c3",
            "https://www.comebackgolf.com/auth/google/app-callback?state=a1b2c3",
            "https://www.comebackgolf.com/auth/google/callback/?state=a1b2c3",
            "https://www.comebackgolf.com/auth/google/callback?state=otro&code=x",
            "https://www.comebackgolf.com/auth/google/callback?code=x",
            "https://www.comebackgolf.com/auth/google/callback?state=a1b2c3&state=a1b2c3",
            "https://www.comebackgolf.com/auth/google/callback?state=a1b2c3&x=%3Cscript%3E&y=';"
        ] {
            XCTAssertNil(URL(string: texto).flatMap { VueltaDeGoogle.direccion(de: $0, para: ida) }, texto)
        }
    }

    func testRefusesAReturnTooLongToBeReal() {
        let larga = String(repeating: "a", count: VueltaDeGoogle.largoMaximo)
        XCTAssertNil(vuelta("https://www.comebackgolf.com/auth/google/callback?state=a1b2c3&code=\(larga)"))
    }

    func testATripWithNoStateTakesAReturnWithNone() {
        let sinEstado = IdaAGoogle(host: "www.comebackgolf.com", ruta: "/auth/google/callback", estado: nil)
        XCTAssertNotNil(VueltaDeGoogle.direccion(de: URL(string: "https://www.comebackgolf.com/auth/google/callback?code=x")!, para: sinEstado))
        XCTAssertNil(VueltaDeGoogle.direccion(de: URL(string: "https://www.comebackgolf.com/auth/google/callback?state=x&code=x")!, para: sinEstado))
    }
}

final class SalidaAGoogleTests: XCTestCase {

    func testAReturnIsWaitedForTenMinutes() {
        let salida = Date(timeIntervalSince1970: 1_000_000)
        XCTAssertTrue(SalidaAGoogle.sigueViva(desde: salida, ahora: salida))
        XCTAssertTrue(SalidaAGoogle.sigueViva(desde: salida, ahora: salida.addingTimeInterval(600)))
        XCTAssertFalse(SalidaAGoogle.sigueViva(desde: salida, ahora: salida.addingTimeInterval(600.001)))
        // The clock moved back: it does not count
        XCTAssertFalse(SalidaAGoogle.sigueViva(desde: salida, ahora: salida.addingTimeInterval(-1)))
    }
}

final class TemaTests: XCTestCase {

    func testTakesOneOfTwoWords() {
        XCTAssertEqual(Tema("claro"), .claro)
        XCTAssertEqual(Tema("oscuro"), .oscuro)
        for otro in [nil, "", "Claro", "Oscuro", "OSCURO", "dark", "claro "] {
            XCTAssertNil(Tema(otro), String(describing: otro))
        }
    }
}
