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
    }

    func testTheIconNumberGoesFrom0To99() {
        XCTAssertEqual(Avisos.numero(0), 0)
        XCTAssertEqual(Avisos.numero(7), 7)
        XCTAssertEqual(Avisos.numero(99), 99)
        XCTAssertNil(Avisos.numero(-1))
        XCTAssertNil(Avisos.numero(100))
        XCTAssertNil(Avisos.numero(nil))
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
