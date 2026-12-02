/// The theme the web app shows, as it tells `BarrasDelSistema.ponTema`: one of two words
public enum Tema: String {
    case claro
    case oscuro

    /// - Returns: nil for anything else, which the plugin rejects
    public init?(_ texto: String?) {
        guard let texto, let tema = Tema(rawValue: texto) else { return nil }
        self = tema
    }
}
