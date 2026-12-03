/**
 What native code tells the page, as JavaScript: one string, used wherever it is said.
 */
public enum AvisoALaPagina {

    /**
     The user is back without having signed in: the page that sent them away keeps its
     button disabled until it sees the page again (web `useVueltaSinEntrar`), and listens
     to this event too
     */
    public static let deQueVolvio = "window.dispatchEvent(new Event('focus'))"
}
