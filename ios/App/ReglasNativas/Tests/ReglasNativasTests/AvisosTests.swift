import UserNotifications
import XCTest
@testable import ReglasNativas

/**
 The rules of `AvisosDelMovil` on iOS (web ADR-018, API ADR-063).

   case | input                                         | result
   -----|-----------------------------------------------|-----------------------------------
   A1   | APNs token bytes                              | lowercase hexadecimal, two per byte
   A2   | `route` "/competitions/1"                     | "/competitions/1"
   A3   | `route` missing, not a string, no leading `/` | nil
   A4   | numero 0, 7, 99                               | the same
   A5   | numero -1, 100, nil                           | nil
   A6   | not determined / authorized, provisional /    | sin_preguntar / concedido /
        | denied                                        | denegado
   A7   | simulator                                     | sandbox
   A8   | no embedded profile (App Store, TestFlight)   | production
   A9   | profile with aps-environment development      | sandbox
   A10  | profile with aps-environment production       | production (ad hoc)
   A11  | profile with no aps-environment               | sandbox
   A12  | app open                                      | banner, badge and list, no sound
   A13  | route "//host" or with a backslash            | nil
   B1   | a tap before the plugin listens               | kept, delivered when it listens
   B2   | a tap with the plugin listening               | delivered at once, nothing kept
   B3   | two taps before it listens                    | the last one
   E1   | several calls wait for APNs                   | one registration, every call answered
   E2   | a call's 20 s run out                         | that call rejected, the others wait
   E3   | APNs answers after a wait ran out             | the expired call is not answered again
   E4   | a call after APNs answered                    | a new registration
 */
final class AvisosTests: XCTestCase {

    func testTheTokenIsLowercaseHex() {
        let token = Data([0x00, 0x0A, 0xFF, 0x7b, 0xC3])
        XCTAssertEqual(Avisos.hex(token), "000aff7bc3")
        XCTAssertEqual(Avisos.hex(Data(repeating: 0xAB, count: 32)).count, 64)
    }

    func testTakesARouteThatStartsWithASlash() {
        XCTAssertEqual(Avisos.ruta("/competitions/1"), "/competitions/1")
        XCTAssertEqual(Avisos.ruta("/"), "/")
    }

    func testDropsAnythingElseAsARoute() {
        XCTAssertNil(Avisos.ruta(nil))
        XCTAssertNil(Avisos.ruta(""))
        XCTAssertNil(Avisos.ruta("competitions/1"))
        XCTAssertNil(Avisos.ruta("https://evil.example/"))
        XCTAssertNil(Avisos.ruta(42))
        XCTAssertNil(Avisos.ruta(["/a"]))
        // Another host for a router, or a backslash a browser reads as a slash
        XCTAssertNil(Avisos.ruta("//evil.example/"))
        XCTAssertNil(Avisos.ruta("/\\evil.example"))
        XCTAssertNil(Avisos.ruta("/matches\\9"))
        // Control characters, and anything longer than a path of the site can be
        XCTAssertNil(Avisos.ruta("/\t/x"))
        XCTAssertNil(Avisos.ruta("/\n/x"))
        XCTAssertNil(Avisos.ruta("/x\u{7F}"))
        XCTAssertNil(Avisos.ruta("/x\u{0}"))
        XCTAssertNil(Avisos.ruta("/" + String(repeating: "a", count: 512)))
        let larga = "/" + String(repeating: "a", count: 511)
        XCTAssertEqual(Avisos.ruta(larga), larga)
    }

    func testTheIconNumberGoesFrom0To99() {
        XCTAssertEqual(Avisos.numero(0), 0)
        XCTAssertEqual(Avisos.numero(7), 7)
        XCTAssertEqual(Avisos.numero(99), 99)
        XCTAssertNil(Avisos.numero(-1))
        XCTAssertNil(Avisos.numero(100))
        XCTAssertNil(Avisos.numero(nil))
        // As the bridge hands it over: numbers from JSON are NSNumber
        XCTAssertEqual(Avisos.numero(NSNumber(value: 3)), 3)
        XCTAssertEqual(Avisos.numero(NSNumber(value: 0)), 0)
    }

    func testABooleanIsNotANumber() {
        // true and false come as NSNumber too, and would read as 1 and 0
        XCTAssertNil(Avisos.numero(true))
        XCTAssertNil(Avisos.numero(false))
        XCTAssertNil(Avisos.numero(NSNumber(value: true)))
        XCTAssertNil(Avisos.numero(NSNumber(value: false)))
        XCTAssertNil(Avisos.numero(kCFBooleanTrue))
    }

    func testNothingElseIsANumber() {
        XCTAssertNil(Avisos.numero("3"))
        XCTAssertNil(Avisos.numero(3.5))
        XCTAssertNil(Avisos.numero(NSNumber(value: 3.5)))
        XCTAssertNil(Avisos.numero([3]))
    }

    func testThePermissionAsTheWebAppReadsIt() {
        XCTAssertEqual(PermisoDeAvisos(.notDetermined), .sinPreguntar)
        XCTAssertEqual(PermisoDeAvisos(.authorized), .concedido)
        XCTAssertEqual(PermisoDeAvisos(.provisional), .concedido)
        XCTAssertEqual(PermisoDeAvisos(.denied), .denegado)
        XCTAssertEqual(PermisoDeAvisos.sinPreguntar.rawValue, "sin_preguntar")
        XCTAssertEqual(PermisoDeAvisos.concedido.rawValue, "concedido")
        XCTAssertEqual(PermisoDeAvisos.denegado.rawValue, "denegado")
    }

    /// The inside of an embedded.mobileprovision, wrapped as Apple signs it
    private func perfil(_ entitlements: String) -> Data {
        var datos = Data([0x30, 0x82, 0x1F, 0x00, 0x06, 0x09])
        datos.append(Data("""
        <?xml version="1.0" encoding="UTF-8"?>
        <plist version="1.0"><dict>
        <key>Entitlements</key>
        <dict>
            \(entitlements)
            <key>application-identifier</key>
            <string>K3ZB78KK3A.com.comebackgolf.app</string>
        </dict>
        </dict></plist>
        """.utf8))
        datos.append(Data([0xA0, 0x82, 0x00, 0xFF]))
        return datos
    }

    func testTheSimulatorIsTheSandbox() {
        XCTAssertEqual(EntornoDeAPNs.de(perfil: nil, simulador: true), .pruebas)
        XCTAssertEqual(EntornoDeAPNs.pruebas.rawValue, "sandbox")
    }

    func testWithNoProfileItIsTheAppStoreOrTestFlight() {
        XCTAssertEqual(EntornoDeAPNs.de(perfil: nil, simulador: false), .produccion)
        XCTAssertEqual(EntornoDeAPNs.produccion.rawValue, "production")
    }

    func testADevelopmentProfileIsTheSandbox() {
        let datos = perfil("<key>aps-environment</key>\n    <string>development</string>")
        XCTAssertEqual(EntornoDeAPNs.de(perfil: datos, simulador: false), .pruebas)
    }

    func testAnAdHocProfileIsProduction() {
        let datos = perfil("<key>aps-environment</key><string>production</string>")
        XCTAssertEqual(EntornoDeAPNs.de(perfil: datos, simulador: false), .produccion)
    }

    func testAProfileWithoutPushIsTheSandbox() {
        // The value of another key that says production does not count
        let datos = perfil("<key>beta-reports-active</key><string>production</string>")
        XCTAssertEqual(EntornoDeAPNs.de(perfil: datos, simulador: false), .pruebas)
    }

    func testWithTheAppOpenTheBannerShowsWithoutSound() {
        XCTAssertTrue(Avisos.enPrimerPlano.contains(.banner))
        XCTAssertTrue(Avisos.enPrimerPlano.contains(.badge))
        XCTAssertTrue(Avisos.enPrimerPlano.contains(.list))
        XCTAssertFalse(Avisos.enPrimerPlano.contains(.sound))
    }

    func testTheNamesTheWebAppUses() {
        XCTAssertEqual(Avisos.eventoDelToque, "avisoTocado")
        XCTAssertEqual(Avisos.plataforma, "IOS")
    }
}

final class ToquesPendientesTests: XCTestCase {

    func testATapBeforeTheListenerIsKeptUntilItListens() {
        var toques = ToquesPendientes()
        XCTAssertNil(toques.toca("/matches/3"))
        XCTAssertEqual(toques.escucha(), "/matches/3")
        // Delivered once
        XCTAssertNil(toques.escucha())
    }

    func testWithTheListenerATapGoesAtOnce() {
        var toques = ToquesPendientes()
        XCTAssertNil(toques.escucha())
        XCTAssertEqual(toques.toca("/matches/4"), "/matches/4")
        XCTAssertNil(toques.escucha())
    }

    func testOnlyTheLastTapIsKept() {
        var toques = ToquesPendientes()
        XCTAssertNil(toques.toca("/a"))
        XCTAssertNil(toques.toca("/b"))
        XCTAssertEqual(toques.escucha(), "/b")
    }
}

final class EsperaDelTokenTests: XCTestCase {

    private final class Llamada {}

    func testSeveralCallsShareOneRegistrationAndAllAreAnswered() {
        var espera = EsperaDelToken<Llamada>()
        let a = Llamada(), b = Llamada(), c = Llamada()
        XCTAssertTrue(espera.espera(a))
        XCTAssertFalse(espera.espera(b))
        XCTAssertFalse(espera.espera(c))
        let contestadas = espera.contesta()
        XCTAssertEqual(contestadas.count, 3)
        XCTAssertTrue(contestadas[0] === a && contestadas[1] === b && contestadas[2] === c)
        XCTAssertTrue(espera.contesta().isEmpty)
    }

    func testAWaitThatRunsOutRejectsOnlyThatCall() {
        var espera = EsperaDelToken<Llamada>()
        let a = Llamada(), b = Llamada()
        _ = espera.espera(a)
        _ = espera.espera(b)
        XCTAssertTrue(espera.caduca(a))
        // Once: a second end of the same wait does nothing
        XCTAssertFalse(espera.caduca(a))
        let contestadas = espera.contesta()
        XCTAssertEqual(contestadas.count, 1)
        XCTAssertTrue(contestadas[0] === b)
    }

    func testAnAnsweredCallIsNotRejectedLater() {
        var espera = EsperaDelToken<Llamada>()
        let a = Llamada()
        _ = espera.espera(a)
        _ = espera.contesta()
        XCTAssertFalse(espera.caduca(a))
    }

    func testACallAfterTheAnswerRegistersAgain() {
        var espera = EsperaDelToken<Llamada>()
        XCTAssertTrue(espera.espera(Llamada()))
        _ = espera.contesta()
        XCTAssertTrue(espera.espera(Llamada()))
    }

    func testTheWaitIsTwentySeconds() {
        XCTAssertEqual(Avisos.esperaDelToken, 20)
    }
}
