import XCTest
@testable import ReglasNativas

/**
 What `CompartirDelMovil.comparte` takes from the web app (app 1.3, web ADR-020): the
 share sheet with the image of a share, its message and its link.

   case | input                                              | result
   -----|----------------------------------------------------|---------------------------
   C1   | PNG in base64, message, the link of a share         | the image and «message link»
   C2   | no image (absent or null)                           | only «message link»
   C3   | url not exactly https://<site>/c/<32>               | nil (the web offers the link)
   C4   | message missing, empty or over 1000 characters      | nil
   C5   | image not a string, not base64, not a PNG, or over  | nil
        | 3 MB once decoded                                   |
   C6   | the sheet closes after sharing / without            | compartido / cancelado
   C7   | the host in capitals                                | taken; the text carries the
        |                                                     | link rebuilt from the site
   C8   | a message of 1000 scalars in fewer characters       | the limit counts scalars, as
        |                                                     | Android counts code points
   C9   | a site with a port                                  | nil
   C10  | an extension cancelled inside the sheet             | the sheet is still open: not
        | (activity type, not completed)                      | closed, nothing answered
   C11  | the sheet still open after 55 s (owner, 17 Dec)     | closed by the app, cancelado,
        |                                                     | before the web's 60 s
   C12  | closed by the person and by the time limit          | answered once
 */
final class CompartirTests: XCTestCase {

    private let sitio = Sitio(URL(string: "https://www.comebackgolf.com"))
    private let url = "https://www.comebackgolf.com/c/AbCdEfGhIjKlMnOpQrStUvWxYz012-_9"
    private let png = Data([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x01])

    private func peticion(imagen: Any? = nil, mensaje: Any? = "Mira", url: Any? = nil) -> LoQueSeComparte? {
        Compartir.peticion(imagen: imagen, mensaje: mensaje, url: url ?? self.url, sitio: sitio)
    }

    func testTheImageTheMessageAndTheLink() {
        let hecha = peticion(imagen: png.base64EncodedString())
        XCTAssertEqual(hecha?.imagen, png)
        XCTAssertEqual(hecha?.texto, "Mira \(url)")
    }

    func testWithNoImageOnlyTheMessageAndTheLink() {
        XCTAssertEqual(peticion(), LoQueSeComparte(imagen: nil, texto: "Mira \(url)"))
        XCTAssertEqual(peticion(imagen: NSNull()), LoQueSeComparte(imagen: nil, texto: "Mira \(url)"))
    }

    func testOnlyTheExactLinkOfAShareOfTheSite() {
        for otra in [
            "http://www.comebackgolf.com/c/AbCdEfGhIjKlMnOpQrStUvWxYz012-_9",
            "https://evil.example/c/AbCdEfGhIjKlMnOpQrStUvWxYz012-_9",
            "https://www.comebackgolf.com/c/AbCdEfGhIjKlMnOpQrStUvWxYz012-_",
            "https://www.comebackgolf.com/c/AbCdEfGhIjKlMnOpQrStUvWxYz012-_9/",
            "https://www.comebackgolf.com/c/AbCdEfGhIjKlMnOpQrStUvWxYz012-_9?x=1",
            "https://www.comebackgolf.com/i/AbCdEfGhIjKlMnOpQrSt-_.AbCdEfGhIjKlMnOpQrSt-_",
            "https://www.comebackgolf.com:443/c/AbCdEfGhIjKlMnOpQrStUvWxYz012-_9",
            "https://u@www.comebackgolf.com/c/AbCdEfGhIjKlMnOpQrStUvWxYz012-_9",
            " https://www.comebackgolf.com/c/AbCdEfGhIjKlMnOpQrStUvWxYz012-_9"
        ] {
            XCTAssertNil(peticion(url: otra), otra)
        }
        XCTAssertNil(peticion(url: 7))
        XCTAssertNil(Compartir.peticion(imagen: nil, mensaje: "Mira", url: url, sitio: nil))
    }

    func testTheMessageIsTextOfAtMost1000Characters() {
        XCTAssertEqual(Compartir.largoMaximoDelMensaje, 1000)
        XCTAssertNotNil(peticion(mensaje: String(repeating: "a", count: 1000)))
        XCTAssertNil(peticion(mensaje: String(repeating: "a", count: 1001)))
        XCTAssertNil(peticion(mensaje: ""))
        XCTAssertNil(peticion(mensaje: nil))
        XCTAssertNil(peticion(mensaje: 7))
    }

    func testOnlyAPngOfAtMost3MegabytesInBase64() {
        XCTAssertEqual(Compartir.topeDeLaImagen, 3 * 1024 * 1024)
        XCTAssertNil(peticion(imagen: 7))
        XCTAssertNil(peticion(imagen: ""))
        XCTAssertNil(peticion(imagen: "no es base64!"))
        XCTAssertNil(peticion(imagen: Data("GIF89a".utf8).base64EncodedString()))
        XCTAssertNil(peticion(imagen: (Data("GIF89a".utf8) + Data(count: 6)).base64EncodedString()))
        XCTAssertNil(peticion(imagen: Data(png.prefix(7)).base64EncodedString()))
        var justa = png
        justa.append(Data(count: Compartir.topeDeLaImagen - png.count))
        XCTAssertEqual(peticion(imagen: justa.base64EncodedString())?.imagen?.count, Compartir.topeDeLaImagen)
        justa.append(0)
        XCTAssertNil(peticion(imagen: justa.base64EncodedString()))
    }

    func testTheHostInCapitalsAndTheLinkRebuilt() {
        let hecha = peticion(url: "https://WWW.ComebackGolf.com/c/AbCdEfGhIjKlMnOpQrStUvWxYz012-_9")
        XCTAssertEqual(hecha?.texto, "Mira \(url)")
    }

    func testTheMessageLimitCountsScalars() {
        // 👍🏽 is one character and two scalars
        XCTAssertNotNil(peticion(mensaje: String(repeating: "👍🏽", count: 500)))
        XCTAssertNil(peticion(mensaje: String(repeating: "👍🏽", count: 501)))
    }

    func testASiteWithAPortSharesNothing() {
        let conPuerto = Sitio(URL(string: "https://www.comebackgolf.com:8443"))
        XCTAssertNil(Compartir.peticion(imagen: nil, mensaje: "Mira", url: url, sitio: conPuerto))
    }

    func testTheSheetClosesOnlyWhenItIsGone() {
        XCTAssertTrue(Compartir.seCerro(actividad: nil, completado: false))
        XCTAssertTrue(Compartir.seCerro(actividad: nil, completado: true))
        XCTAssertTrue(Compartir.seCerro(actividad: "net.whatsapp.WhatsApp.ShareExtension", completado: true))
        // Cancelled inside an extension: back to the sheet, still open
        XCTAssertFalse(Compartir.seCerro(actividad: "net.whatsapp.WhatsApp.ShareExtension", completado: false))
    }

    func testTheSheetIsClosedBeforeTheWebGivesUp() {
        XCTAssertEqual(Compartir.plazoDeLaHoja, 55)
        // The web's ESPERA_MAXIMA_MS (compartirDelMovil.js) is 60 s
        XCTAssertLessThan(Compartir.plazoDeLaHoja, 60)
    }

    func testAnsweredOnce() {
        let una = UnaSolaVez()
        XCTAssertTrue(una.primera())
        XCTAssertFalse(una.primera())
        XCTAssertFalse(una.primera())
    }

    func testWhatTheSheetAnswers() {
        XCTAssertEqual(Compartir.resultado(completado: true), "compartido")
        XCTAssertEqual(Compartir.resultado(completado: false), "cancelado")
    }
}
