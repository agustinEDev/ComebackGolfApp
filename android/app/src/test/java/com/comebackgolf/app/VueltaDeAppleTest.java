package com.comebackgolf.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.content.Intent;
import android.net.Uri;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

/**
 * The return from Apple that the app accepts from an Intent (web ADR-016). Where it
 * comes from (site, path, scheme, authority) is checked as Google's is
 * (VueltaAlSitio, VueltaDeGoogleTest); here, the Apple path and what its query may
 * carry:
 *
 *   A1  ticket and state, or error and state, as the API writes them | loaded, rebuilt
 *   A2  `error=generic` with no state (the API could not check it)   | accepted (the page shows its error)
 *   A2  any other error with no state                                | ignored: the API never writes it
 *   A2  a ticket with no state                                       | ignored: the API never writes it
 *   A3  another path, the web's own one included, or another site     | ignored
 *   A4  any other key, a key twice, an escaped key                    | ignored
 *   A5  a value out of its form or its length                         | ignored
 *   A6  ticket and error together, or neither, or no query            | ignored
 *   A7  an endless query                                              | ignored
 */
@RunWith(RobolectricTestRunner.class)
public class VueltaDeAppleTest {

    private static final String SITIO = "https://www.comebackgolf.com";
    private static final String BUENA = SITIO + "/auth/apple/app-callback";
    private static final String ESTADO = "login%3A0123456789abcdef0123456789abcdef.app";
    private static final String TICKET = "a1b2c3d4.AbC-d_e0123456789";

    private static String de(String direccion) {
        return VueltaDeApple.de(new Intent(Intent.ACTION_VIEW, Uri.parse(direccion)), SITIO);
    }

    /** An address that was never parsed from text, as another app can send it */
    private static String deLaConsulta(String consulta) {
        Uri direccion = new Uri.Builder()
            .scheme("https")
            .encodedAuthority("www.comebackgolf.com")
            .encodedPath(VueltaDeApple.RUTA)
            .encodedQuery(consulta)
            .build();
        return VueltaDeApple.de(new Intent(Intent.ACTION_VIEW, direccion), SITIO);
    }

    @Test
    public void a1WhatTheApiWritesIsAccepted() {
        assertEquals(BUENA + "?ticket=" + TICKET + "&state=" + ESTADO, de(BUENA + "?ticket=" + TICKET + "&state=" + ESTADO));
        assertEquals(
            BUENA + "?error=user_cancelled_authorize&state=" + ESTADO,
            de(BUENA + "?error=user_cancelled_authorize&state=" + ESTADO)
        );
        assertEquals(
            BUENA + "?ticket=" + TICKET + "&state=link%3A0123456789abcdef0123456789abcdef.app",
            de(BUENA + "?ticket=" + TICKET + "&state=link%3A0123456789abcdef0123456789abcdef.app")
        );
    }

    @Test
    public void a1ItIsRebuiltInItsOwnOrderAndEscaping() {
        // The state with its colon as written by the `intent:` link of the web page, or
        // not escaped at all: the same state, written back escaped
        assertEquals(
            BUENA + "?ticket=" + TICKET + "&state=" + ESTADO,
            de(BUENA + "?state=login:0123456789abcdef0123456789abcdef.app&ticket=" + TICKET)
        );
        // A value escaped needlessly reaches the page as its plain characters
        assertEquals(BUENA + "?ticket=a.b&state=" + ESTADO, de(BUENA + "?ticket=a%2Eb&state=" + ESTADO));
        // No fragment
        assertEquals(BUENA + "?error=generic&state=" + ESTADO, de(BUENA + "?error=generic&state=" + ESTADO + "#x"));
    }

    @Test
    public void a2AnErrorWithNoStateIsAccepted() {
        assertEquals(BUENA + "?error=generic", de(BUENA + "?error=generic"));
    }

    @Test
    public void a2OnlyTheGenericErrorComesWithNoState() {
        // The API only sends `generic` when it could not check the state
        for (String error : new String[] { "user_cancelled_authorize", "otro", "genericx", "generi" }) {
            assertNull(error, de(BUENA + "?error=" + error));
            // With its state, any error of that form is still the page's to show
            assertEquals(BUENA + "?error=" + error + "&state=" + ESTADO, de(BUENA + "?error=" + error + "&state=" + ESTADO));
        }
    }

    @Test
    public void a2ATicketWithNoStateIsIgnored() {
        // Without a state the activity takes any awaited Apple return: only for an error
        assertNull(de(BUENA + "?ticket=" + TICKET));
    }

    @Test
    public void a3AnotherPathOrSiteIsIgnored() {
        for (String direccion : new String[] {
            SITIO + "/auth/apple/callback?ticket=a&state=" + ESTADO, // the web's own return
            SITIO + "/auth/google/app-callback?ticket=a&state=" + ESTADO,
            SITIO + "/auth/apple/app-callback/?ticket=a&state=" + ESTADO,
            SITIO + "/auth/apple/app%2Dcallback?ticket=a&state=" + ESTADO,
            SITIO + "/AUTH/apple/app-callback?ticket=a&state=" + ESTADO,
            "https://api.comebackgolf.com/auth/apple/app-callback?ticket=a&state=" + ESTADO,
            "https://atacante.net/auth/apple/app-callback?ticket=a&state=" + ESTADO,
            "https://usuario@www.comebackgolf.com/auth/apple/app-callback?ticket=a&state=" + ESTADO,
            "https://www.comebackgolf.com:443/auth/apple/app-callback?ticket=a&state=" + ESTADO,
            "http://www.comebackgolf.com/auth/apple/app-callback?ticket=a&state=" + ESTADO,
        }) {
            assertNull(direccion, de(direccion));
        }
        assertNull(VueltaDeApple.de(null, SITIO));
        assertNull(VueltaDeApple.de(new Intent(Intent.ACTION_SEND, Uri.parse(BUENA + "?error=generic")), SITIO));
        assertNull(VueltaDeApple.de(new Intent(Intent.ACTION_VIEW, Uri.parse(BUENA + "?error=generic")), null));
    }

    @Test
    public void a4OnlyTicketStateAndErrorEachOnce() {
        for (String consulta : new String[] {
            "ticket=a&state=" + ESTADO + "&code=x",
            "code=x&state=" + ESTADO,
            "ticket=a&state=" + ESTADO + "&redirect=https://atacante.net",
            "ticket=a&ticket=b&state=" + ESTADO,
            "ticket=a&state=" + ESTADO + "&state=" + ESTADO,
            "error=generic&error=generic",
            "tick%65t=a&state=" + ESTADO,
            "TICKET=a&state=" + ESTADO,
            "ticket=a&state=" + ESTADO + "&",
            "&ticket=a&state=" + ESTADO,
            "ticket=a&&state=" + ESTADO,
            "ticket&state=" + ESTADO,
            "=a&ticket=a",
        }) {
            assertNull(consulta, deLaConsulta(consulta));
        }
    }

    @Test
    public void a5AValueOutOfItsFormIsIgnored() {
        for (String consulta : new String[] {
            // The state: only the app's, as the API writes it
            "ticket=a&state=login%3A0123456789abcdef0123456789abcdef",
            "ticket=a&state=login%3A0123456789ABCDEF0123456789abcdef.app",
            "ticket=a&state=login%3A0123456789abcdef0123456789abcde.app",
            "ticket=a&state=otro%3A0123456789abcdef0123456789abcdef.app",
            "ticket=a&state=login%3A0123456789abcdef0123456789abcdef.appx",
            "ticket=a&state=",
            // The ticket: base64url and dots
            "ticket=&state=" + ESTADO,
            "ticket=a+b&state=" + ESTADO,
            "ticket=a%20b&state=" + ESTADO,
            "ticket=a%2Fb&state=" + ESTADO,
            "ticket=a%23b&state=" + ESTADO,
            "ticket=a%00&state=" + ESTADO,
            "ticket=%3Cscript%3E&state=" + ESTADO,
            "ticket=%C3%B1&state=" + ESTADO,
            "ticket=a%zz&state=" + ESTADO,
            "ticket=a#b&state=" + ESTADO,
            "ticket=a b&state=" + ESTADO,
            // The error: lowercase and underscores
            "error=&state=" + ESTADO,
            "error=Generic&state=" + ESTADO,
            "error=access-denied&state=" + ESTADO,
            "error=%0Agenerico&state=" + ESTADO,
        }) {
            assertNull(consulta, deLaConsulta(consulta));
        }
    }

    @Test
    public void a5EachValueHasItsLength() {
        String ticket = "a".repeat(VueltaDeApple.LARGO_DEL_TICKET);
        assertEquals(BUENA + "?ticket=" + ticket + "&state=" + ESTADO, de(BUENA + "?ticket=" + ticket + "&state=" + ESTADO));
        assertNull(de(BUENA + "?ticket=" + ticket + "a&state=" + ESTADO));

        String error = "e".repeat(VueltaDeApple.LARGO_DEL_ERROR);
        assertEquals(BUENA + "?error=" + error + "&state=" + ESTADO, de(BUENA + "?error=" + error + "&state=" + ESTADO));
        assertNull(de(BUENA + "?error=" + error + "e&state=" + ESTADO));
    }

    @Test
    public void a6ExactlyOneOfTicketAndError() {
        assertNull(de(BUENA + "?ticket=a&error=generic&state=" + ESTADO));
        assertNull(de(BUENA + "?state=" + ESTADO));
        assertNull(de(BUENA));
        assertNull(de(BUENA + "?"));
    }

    @Test
    public void a7AnEndlessQueryIsIgnoredBeforeItIsRead() {
        String larga = "ticket=a&state=" + ESTADO + "&x=" + "a".repeat(VueltaAlSitio.LARGO_MAXIMO);
        assertNull(deLaConsulta(larga));
    }

    @Test
    public void theSiteIsTheOneTheAppLoads() {
        assertEquals(
            "https://pruebas.example/auth/apple/app-callback?error=generic",
            VueltaDeApple.de(
                new Intent(Intent.ACTION_VIEW, Uri.parse("https://pruebas.example/auth/apple/app-callback?error=generic")),
                "https://pruebas.example"
            )
        );
        assertNull(
            VueltaDeApple.de(
                new Intent(Intent.ACTION_VIEW, Uri.parse(BUENA + "?error=generic")),
                "https://pruebas.example"
            )
        );
    }
}
