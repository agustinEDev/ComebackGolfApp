import AuthenticationServices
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

final class PuertaDelPuenteTests: XCTestCase {

    func testOnlyThePluginsTheWebAppUsesAreReached() {
        XCTAssertTrue(PuertaDelPuente.deja(tipo: "message", plugin: "BarrasDelSistema"))
        XCTAssertTrue(PuertaDelPuente.deja(tipo: "message", plugin: "Console"))
        XCTAssertTrue(PuertaDelPuente.deja(tipo: "message", plugin: "EntrarConApple"))
        XCTAssertTrue(PuertaDelPuente.deja(tipo: "message", plugin: "AvisosDelMovil"))
        XCTAssertEqual(PuertaDelPuente.permitidos, ["AvisosDelMovil", "BarrasDelSistema", "CompartirDelMovil", "Console", "EntrarConApple"])
    }

    func testNoPluginIsReachedByItsClassNameOrAnyOtherName() {
        // A class name makes Capacitor build a fresh core plugin over the blocking one
        for plugin in [
            "CAPHttpPlugin", "CAPCookiesPlugin", "CAPWebViewPlugin", "CAPSystemBarsPlugin",
            "CAPConsolePlugin", "BlockedHttpPlugin", "BarrasDelSistemaPlugin", "GoogleEnPestanaPlugin",
            "CapacitorHttp", "CapacitorCookies", "WebView", "SystemBars", "GoogleEnPestana",
            "App", "", "barrasdelsistema", "BarrasDelSistema ", "Console\u{0}",
            "EntrarConApplePlugin", "entrarconapple", "EntrarConApple ",
            "AvisosDelMovilPlugin", "avisosdelmovil", "AvisosDelMovil "
        ] {
            XCTAssertFalse(PuertaDelPuente.deja(tipo: "message", plugin: plugin), plugin)
        }
        XCTAssertFalse(PuertaDelPuente.deja(tipo: "message", plugin: nil))
    }

    func testCordovaCallsNeverPassAndErrorsOnlyGetLogged() {
        XCTAssertFalse(PuertaDelPuente.deja(tipo: "cordova", plugin: "BarrasDelSistema"))
        XCTAssertFalse(PuertaDelPuente.deja(tipo: "cordova", plugin: "CAPHttpPlugin"))
        XCTAssertTrue(PuertaDelPuente.deja(tipo: "js.error", plugin: nil))
        for tipo in [nil, "", "Message", "other"] {
            XCTAssertFalse(PuertaDelPuente.deja(tipo: tipo, plugin: "BarrasDelSistema"), String(describing: tipo))
        }
    }
}

final class MarcosDeLaIdaTests: XCTestCase {

    private let sitio = Origen(URL(string: "https://www.comebackgolf.com"))

    func testOnlyAMainFrameNavigationStartedByTheSiteOpensGoogle() {
        XCTAssertTrue(IdaAGoogle.laPideElSitio(
            destinoPrincipal: true, origenPrincipal: true,
            origen: ("https", "www.comebackgolf.com", 0), sitio: sitio))
    }

    func testAnythingElseDoesNot() {
        let casos: [(Bool?, Bool?, (String, String, Int)?, Origen?)] = [
            (nil, true, ("https", "www.comebackgolf.com", 0), sitio),   // a new window
            (false, true, ("https", "www.comebackgolf.com", 0), sitio), // an iframe
            (true, false, ("https", "www.comebackgolf.com", 0), sitio), // started by an iframe
            (true, nil, ("https", "www.comebackgolf.com", 0), sitio),
            (true, true, ("https", "evil.com", 0), sitio),
            (true, true, ("capacitor", "localhost", 0), sitio),
            (true, true, nil, sitio),
            (true, true, ("https", "www.comebackgolf.com", 0), nil)
        ]
        for (indice, caso) in casos.enumerated() {
            XCTAssertFalse(IdaAGoogle.laPideElSitio(
                destinoPrincipal: caso.0, origenPrincipal: caso.1, origen: caso.2, sitio: caso.3), "\(indice)")
        }
    }
}

final class RutasDeGoogleTests: XCTestCase {

    func testOnlyGooglesTwoAuthorizationPaths() {
        let sitio = Sitio(URL(string: "https://www.comebackgolf.com"))!
        let vuelta = "redirect_uri=https%3A%2F%2Fwww.comebackgolf.com%2Fauth%2Fgoogle%2Fcallback&state=s"
        for ruta in ["/o/oauth2/v2/auth", "/o/oauth2/auth"] {
            XCTAssertNotNil(IdaAGoogle.de(URL(string: "https://accounts.google.com\(ruta)?\(vuelta)")!, sitio: sitio), ruta)
        }
        for ruta in [
            "/o/oauth2/", "/o/oauth2/v2/auth/", "/o/oauth2/token", "/o/oauth2/v2/../../signin",
            "/o/oauth2/%2e%2e/signin", "/o/oauth2/v2/%61uth", "/o/oauth2/v3/auth", "/O/oauth2/auth"
        ] {
            XCTAssertNil(IdaAGoogle.de(URL(string: "https://accounts.google.com\(ruta)?\(vuelta)")!, sitio: sitio), ruta)
        }
    }
}

final class PreguntaDeCapacitorTests: XCTestCase {

    func testTheCookiePromptsOfCapacitorsBridgeScriptAreItsOwn() {
        // As native-bridge.js writes them: JSON.stringify of { type } and { type, action, domain }
        XCTAssertTrue(PreguntaDeCapacitor.esSuya(#"{"type":"CapacitorCookies.get"}"#))
        XCTAssertTrue(PreguntaDeCapacitor.esSuya(
            #"{"type":"CapacitorCookies.set","action":"__Host-x=1; HttpOnly","domain":"https://api.comebackgolf.com"}"#))
        // Anything JSONSerialization reads as the same object, as Capacitor reads it
        XCTAssertTrue(PreguntaDeCapacitor.esSuya(" { \"type\" : \"CapacitorCookies.set\" } "))
        XCTAssertTrue(PreguntaDeCapacitor.esSuya(#"{"domain":"x","type":"CapacitorCookies.get","extra":[1]}"#))
        // And any other Capacitor prompt a newer version could add
        XCTAssertTrue(PreguntaDeCapacitor.esSuya(#"{"type":"CapacitorHttp.request"}"#))
    }

    func testEveryOtherPromptIsAPrompt() {
        for texto in [
            "", "¿Cuántos golpes?", "CapacitorCookies.get", #""CapacitorCookies.get""#,
            #"["CapacitorCookies.get"]"#, #"{"type":1}"#, #"{"type":null}"#, #"{"tipo":"CapacitorCookies.get"}"#,
            #"{"type":"capacitorCookies.get"}"#, #"{"type":"Cookies.get"}"#, "{", "null", "42"
        ] {
            XCTAssertFalse(PreguntaDeCapacitor.esSuya(texto), texto)
        }
    }
}

final class CarpetasSinCopiaTests: XCTestCase {

    private let biblioteca = URL(fileURLWithPath: "/app/Library", isDirectory: true)
    private let documentos = URL(fileURLWithPath: "/app/Documents", isDirectory: true)

    func testTheWebViewFoldersAreMarkedBeforeTheWebViewCreatesThem() {
        let carpetas = CarpetasSinCopia.aMarcar(biblioteca: biblioteca, documentos: documentos, dentro: [])
        XCTAssertEqual(carpetas.map(\.path), ["/app/Documents", "/app/Library/WebKit", "/app/Library/Cookies"])
    }

    func testEveryFolderOfTheLibraryButTheCachesOnce() {
        let dentro = ["Preferences", "Caches", "WebKit", "Application Support", "Cookies"]
            .map { biblioteca.appendingPathComponent($0, isDirectory: true) }
        let carpetas = CarpetasSinCopia.aMarcar(biblioteca: biblioteca, documentos: documentos, dentro: dentro)
        XCTAssertEqual(carpetas.map(\.path).sorted(), [
            "/app/Documents", "/app/Library/Application Support", "/app/Library/Cookies",
            "/app/Library/Preferences", "/app/Library/WebKit"
        ])
    }
}

final class EntradaConAppleTests: XCTestCase {

    private let sha = String(repeating: "0123456789abcdef", count: 4)

    func testTakesTheSha256OfTheNonceInLowercaseHex() {
        XCTAssertTrue(EntradaConApple.esUnNonceValido(sha))
        XCTAssertTrue(EntradaConApple.esUnNonceValido(String(repeating: "f", count: 64)))
    }

    func testRefusesAnyOtherNonce() {
        let sinUltimo = String(sha.dropLast())
        let sinPrimero = String(sha.dropFirst())
        let sinDos = String(sha.dropLast(2))
        let casos: [String] = [
            "", sinUltimo, sha + "0", sha.uppercased(),
            sinUltimo + "g", sinUltimo + " ", " " + sinPrimero,
            sinUltimo + "\u{0}", sinUltimo + "\n",
            sinUltimo + "٣", // an Arabic-Indic digit
            sinDos + "é", // 64 bytes, 63 characters
            "Zm9vYmFyYmF6cXV4Zm9vYmFyYmF6cXV4Zm9vYmFyYmF6cXV4Zm9vYmFyYmF6cXV4" // base64url, 64 chars
        ]
        for nonce in casos {
            XCTAssertFalse(EntradaConApple.esUnNonceValido(nonce), nonce)
        }
        XCTAssertFalse(EntradaConApple.esUnNonceValido(nil))
    }

    func testTheErrorDomainAndTheCancelCodeAreTheSdkOnes() {
        XCTAssertEqual(EntradaConApple.dominioDelError, ASAuthorizationError.errorDomain)
        XCTAssertEqual(EntradaConApple.cancelado, ASAuthorizationError.Code.canceled.rawValue)
    }

    func testOnlyClosingTheSheetIsACancel() {
        XCTAssertEqual(
            EntradaConApple.falloDe(dominio: ASAuthorizationError.errorDomain, codigo: ASAuthorizationError.Code.canceled.rawValue),
            .cancelado)
        // The code the web app reads first
        XCTAssertEqual(EntradaConApple.Fallo.cancelado.rawValue, "cancelado")
        for (dominio, codigo) in [
            (ASAuthorizationError.errorDomain, ASAuthorizationError.Code.unknown.rawValue),
            (ASAuthorizationError.errorDomain, ASAuthorizationError.Code.failed.rawValue),
            (ASAuthorizationError.errorDomain, ASAuthorizationError.Code.invalidResponse.rawValue),
            (ASAuthorizationError.errorDomain, ASAuthorizationError.Code.notHandled.rawValue),
            (NSURLErrorDomain, 1001),
            ("", 1001)
        ] {
            XCTAssertEqual(EntradaConApple.falloDe(dominio: dominio, codigo: codigo), .fallo, "\(dominio) \(codigo)")
        }
    }

    func testAFailureCarriesApplesNumericCodeAndNothingElse() {
        for codigo in [1000, 1001, 1004, 1006] {
            let datos = EntradaConApple.datosDelFallo(dominio: ASAuthorizationError.errorDomain, codigo: codigo)
            XCTAssertEqual(datos?.count, 1)
            XCTAssertEqual(datos?["codigo"] as? Int, codigo)
        }
        // Not Apple's: no code (it could be anything)
        XCTAssertNil(EntradaConApple.datosDelFallo(dominio: NSURLErrorDomain, codigo: 1000))
        XCTAssertNil(EntradaConApple.datosDelFallo(dominio: "", codigo: 1000))
    }

    func testThePageIsToldOnlyForTheMainFrameOrANewWindow() {
        XCTAssertTrue(EntradaConApple.avisaALaPagina(destinoPrincipal: true))
        XCTAssertTrue(EntradaConApple.avisaALaPagina(destinoPrincipal: nil))
        XCTAssertFalse(EntradaConApple.avisaALaPagina(destinoPrincipal: false))
    }

    func testTheEventThePageListensTo() {
        XCTAssertEqual(AvisoALaPagina.deQueVolvio, "window.dispatchEvent(new Event('focus'))")
    }

    func testTheCodesTheWebAppReads() {
        XCTAssertEqual(EntradaConApple.Fallo.nonceInvalido.rawValue, "nonce_invalido")
        XCTAssertEqual(EntradaConApple.Fallo.fallo.rawValue, "fallo")
    }

    private func nombre(_ propio: String?, _ apellido: String?) -> PersonNameComponents {
        var nombre = PersonNameComponents()
        nombre.givenName = propio
        nombre.familyName = apellido
        return nombre
    }

    func testResolvesWithTheCodeTheTokenAndTheName() {
        let respuesta = EntradaConApple.respuesta(
            codigo: Data("c0de".utf8), token: Data("ey.token".utf8), nombre: nombre(" Ana ", "García\n"))
        XCTAssertEqual(respuesta, [
            "authorizationCode": "c0de", "identityToken": "ey.token",
            "givenName": "Ana", "familyName": "García"
        ])
    }

    func testLeavesOutTheNamesAppleDoesNotGive() {
        let token = Data("ey.token".utf8)
        let codigo = Data("c0de".utf8)
        let solo = ["authorizationCode": "c0de", "identityToken": "ey.token"]
        XCTAssertEqual(EntradaConApple.respuesta(codigo: codigo, token: token, nombre: nil), solo)
        XCTAssertEqual(EntradaConApple.respuesta(codigo: codigo, token: token, nombre: nombre(nil, nil)), solo)
        XCTAssertEqual(EntradaConApple.respuesta(codigo: codigo, token: token, nombre: nombre("  ", "")), solo)
        XCTAssertEqual(
            EntradaConApple.respuesta(codigo: codigo, token: token, nombre: nombre(nil, "Pérez")),
            solo.merging(["familyName": "Pérez"]) { $1 })
        XCTAssertEqual(
            EntradaConApple.respuesta(codigo: codigo, token: token, nombre: nombre("Ana", nil)),
            solo.merging(["givenName": "Ana"]) { $1 })
    }

    func testNoCodeOrNoTokenIsAFailure() {
        let bien = Data("x".utf8)
        let malo = Data([0xFF, 0xFE])
        for (codigo, token) in [(nil, bien), (bien, nil), (Data(), bien), (bien, Data()), (malo, bien), (bien, malo)] {
            XCTAssertNil(EntradaConApple.respuesta(codigo: codigo, token: token, nombre: nil))
        }
    }

    func testAppleSignInAuthorizationNeverLoadsInTheWebView() {
        for texto in [
            "https://appleid.apple.com/auth/authorize?client_id=x",
            "https://APPLEID.apple.com/auth/authorize",
            "https://appleid.apple.com./auth/authorize",
            "http://appleid.apple.com/auth/authorize",
            "https://appleid.apple.com:443/auth/authorize",
            "https://user@appleid.apple.com/auth/authorize",
            "https://appleid.apple.com/auth/",
            "https://appleid.apple.com/auth",
            "https://appleid.apple.com/auth/authorize/continue",
            "https://appleid.apple.com/account/../auth/authorize"
        ] {
            XCTAssertTrue(EntradaConApple.esLaAutorizacionDeApple(URL(string: texto)), texto)
        }
    }

    func testEverythingElseIsLeftToTheOtherRules() {
        for texto in [
            // Other pages of Apple's account site: Capacitor's default (Safari)
            "https://appleid.apple.com/", "https://appleid.apple.com/account/manage",
            "https://appleid.apple.com/authorize", "https://appleid.apple.com/authx/authorize",
            "https://appleid.apple.com/?r=/auth/authorize",
            "https://www.comebackgolf.com/auth/apple/callback",
            "https://api.comebackgolf.com/api/v1/auth/apple/callback",
            "https://accounts.google.com/o/oauth2/v2/auth",
            "https://apple.com/auth/authorize", "https://idmsa.apple.com/auth/authorize",
            "https://appleid.apple.com.evil.com/auth/authorize", "https://evilappleid.apple.com/auth/authorize",
            "https://www.comebackgolf.com/?r=https://appleid.apple.com/auth/authorize",
            "capacitor://localhost/error.html", "about:blank"
        ] {
            XCTAssertFalse(EntradaConApple.esLaAutorizacionDeApple(URL(string: texto)), texto)
        }
        XCTAssertFalse(EntradaConApple.esLaAutorizacionDeApple(nil))
    }
}

final class UnaHojaALaVezTests: XCTestCase {

    private final class Hoja {}
    private var turno = UnaHojaALaVez<Hoja, String>()

    func testTheFirstSheetStartsAtOnceAndAnswersItsCallOnce() {
        let hoja = Hoja()
        let comienzo = turno.empieza(hoja, "primera")
        XCTAssertNil(comienzo.sustituida)
        XCTAssertTrue(comienzo.arrancaYa)
        XCTAssertTrue(turno.abierta)
        XCTAssertEqual(turno.termina(hoja), "primera")
        XCTAssertFalse(turno.abierta)
        XCTAssertNil(turno.termina(hoja))
    }

    func testANewCallReplacesTheShownSheetAndWaitsForItToClose() {
        let vieja = Hoja()
        let nueva = Hoja()
        _ = turno.empieza(vieja, "vieja")
        let comienzo = turno.empieza(nueva, "nueva")
        XCTAssertTrue(comienzo.sustituida?.hoja === vieja)
        XCTAssertEqual(comienzo.sustituida?.llamada, "vieja")
        XCTAssertEqual(comienzo.sustituida?.mostrada, true)
        // Not in the same turn as the old one's cancel
        XCTAssertFalse(comienzo.arrancaYa)
        // The old sheet's answer to the cancel is not an answer to any call...
        XCTAssertNil(turno.termina(vieja))
        // ...it starts the new one, once
        XCTAssertTrue(turno.cerro(vieja) === nueva)
        XCTAssertNil(turno.cerro(vieja))
        XCTAssertEqual(turno.termina(nueva), "nueva")
    }

    func testIfTheOldSheetNeverAnswersTheFallbackStartsTheNewOneOnce() {
        let vieja = Hoja()
        let nueva = Hoja()
        _ = turno.empieza(vieja, "vieja")
        _ = turno.empieza(nueva, "nueva")
        // The fallback and the late answer go through the same door: only the first starts it
        XCTAssertTrue(turno.cerro(vieja) === nueva)
        XCTAssertNil(turno.cerro(vieja))
        XCTAssertTrue(turno.abierta)
    }

    func testASheetThatNeverShowedIsReplacedWithoutCancellingIt() {
        let primera = Hoja()
        let segunda = Hoja()
        let tercera = Hoja()
        _ = turno.empieza(primera, "1")
        _ = turno.empieza(segunda, "2")
        let comienzo = turno.empieza(tercera, "3")
        XCTAssertTrue(comienzo.sustituida?.hoja === segunda)
        XCTAssertEqual(comienzo.sustituida?.llamada, "2")
        XCTAssertEqual(comienzo.sustituida?.mostrada, false)
        // Still waiting for the first one to close
        XCTAssertFalse(comienzo.arrancaYa)
        XCTAssertNil(turno.cerro(segunda))
        XCTAssertTrue(turno.cerro(primera) === tercera)
        XCTAssertEqual(turno.termina(tercera), "3")
    }

    func testAnAnswerFromASheetThatIsNotTheOpenOneIsDropped() {
        let hoja = Hoja()
        XCTAssertNil(turno.termina(hoja))
        XCTAssertNil(turno.cerro(hoja))
        _ = turno.empieza(hoja, "una")
        XCTAssertNil(turno.termina(Hoja()))
        XCTAssertNil(turno.cerro(Hoja()))
        // The open sheet is not a closing one
        XCTAssertNil(turno.cerro(hoja))
        XCTAssertTrue(turno.abierta)
        XCTAssertEqual(turno.termina(hoja), "una")
    }

    func testASheetShownAfterWaitingIsCancelledWhenReplaced() {
        let primera = Hoja()
        let segunda = Hoja()
        _ = turno.empieza(primera, "1")
        _ = turno.empieza(segunda, "2")
        XCTAssertTrue(turno.cerro(primera) === segunda)
        let comienzo = turno.empieza(Hoja(), "3")
        XCTAssertEqual(comienzo.sustituida?.mostrada, true)
        XCTAssertFalse(comienzo.arrancaYa)
        XCTAssertNotNil(turno.cerro(segunda))
    }

    private final class Ancla {}

    func testTheCancelledSheetsCallAndAnchorLiveUntilItCloses() {
        var conAncla = UnaHojaALaVez<Hoja, Ancla>()
        let vieja = Hoja()
        weak var anclaVieja: Ancla?
        do {
            let ancla = Ancla()
            anclaVieja = ancla
            _ = conAncla.empieza(vieja, ancla)
        }
        _ = conAncla.empieza(Hoja(), Ancla())
        // The sheet being cancelled may still need where it hangs from
        XCTAssertNotNil(anclaVieja)
        _ = conAncla.cerro(vieja)
        XCTAssertNil(anclaVieja)
    }

    func testOnceTheOldOneClosedANewCallStartsAtOnceAgain() {
        let primera = Hoja()
        let segunda = Hoja()
        _ = turno.empieza(primera, "1")
        _ = turno.empieza(segunda, "2")
        _ = turno.cerro(primera)
        _ = turno.termina(segunda)
        XCTAssertTrue(turno.empieza(Hoja(), "3").arrancaYa)
    }
}
