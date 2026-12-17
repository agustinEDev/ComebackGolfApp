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

    func testWhatTheSheetAnswers() {
        XCTAssertEqual(Compartir.resultado(completado: true), "compartido")
        XCTAssertEqual(Compartir.resultado(completado: false), "cancelado")
    }
}
