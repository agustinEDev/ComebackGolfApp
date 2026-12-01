package com.comebackgolf.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.content.Intent;
import android.net.Uri;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

/**
 * The return from Google that the app accepts from an Intent (web ADR-014):
 *
 *   N1  the app's return address, with its query        | loaded, rebuilt from its parts
 *   N2  another path, the web's own one included        | ignored
 *   N3  another host, or one that only looks like ours  | ignored
 *   N4  http, another scheme, a port                    | ignored
 *   N5  userinfo, tricks in the authority, too long     | ignored
 *   N6  not a VIEW intent, or no address                | ignored
 */
@RunWith(RobolectricTestRunner.class)
public class VueltaDeGoogleTest {

    private static final String SITIO = "https://www.comebackgolf.com";
    private static final String BUENA = SITIO + "/auth/google/app-callback";

    private static String de(String direccion) {
        return VueltaDeGoogle.de(new Intent(Intent.ACTION_VIEW, Uri.parse(direccion)), SITIO);
    }

    @Test
    public void n1TheAppReturnAddressIsAccepted() {
        assertEquals(BUENA + "?code=4%2F0Abc-d_e&state=login%3Aabc.app", de(BUENA + "?code=4%2F0Abc-d_e&state=login%3Aabc.app"));
        assertEquals(BUENA + "?error=access_denied&state=x", de(BUENA + "?error=access_denied&state=x"));
        // Without a query the web page shows its own error
        assertEquals(BUENA, de(BUENA));
    }

    @Test
    public void n1TheFragmentIsDropped() {
        // Nothing of the flow travels in the fragment, and the page never reads it
        assertEquals(BUENA + "?code=a", de(BUENA + "?code=a#Intent;package=otra;end"));
    }

    @Test
    public void n2AnotherPathIsIgnored() {
        for (String ruta : new String[] {
            "/auth/google/callback", // the web's own return: never the app's
            "/auth/google/app-callback/",
            "/auth/google/app-callback/otra",
            "/auth/google/app-callbackx",
            "/AUTH/google/app-callback",
            "/auth/google/../google/app-callback",
            "/auth/google/app-callback%2F..",
            // Decoded it would read as ours: it is compared as written
            "/auth/google/app%2Dcallback",
            "/auth%2Fgoogle%2Fapp-callback",
            "//auth/google/app-callback",
            "/start",
            "/",
            "",
        }) {
            assertNull(ruta, de(SITIO + ruta + "?code=a&state=b"));
        }
    }

    @Test
    public void n3AnotherHostIsIgnored() {
        for (String sitio : new String[] {
            "https://comebackgolf.com",
            "https://api.comebackgolf.com",
            "https://www.comebackgolf.com.atacante.net",
            "https://atacante.net",
            "https://WWW.COMEBACKGOLF.COM",
            "https://www.comebackgolf.com.",
            "https://xwww.comebackgolf.com",
        }) {
            assertNull(sitio, de(sitio + "/auth/google/app-callback?code=a&state=b"));
        }
    }

    @Test
    public void n4AnotherSchemeOrAPortIsIgnored() {
        for (String direccion : new String[] {
            "http://www.comebackgolf.com/auth/google/app-callback?code=a",
            "HTTPS://www.comebackgolf.com/auth/google/app-callback?code=a",
            "intent://www.comebackgolf.com/auth/google/app-callback?code=a",
            "file://www.comebackgolf.com/auth/google/app-callback",
            "javascript://www.comebackgolf.com/auth/google/app-callback",
            "https://www.comebackgolf.com:443/auth/google/app-callback?code=a",
            "https://www.comebackgolf.com:8443/auth/google/app-callback?code=a",
            "https://www.comebackgolf.com:/auth/google/app-callback?code=a",
        }) {
            assertNull(direccion, de(direccion));
        }
    }

    @Test
    public void n5TricksInTheAuthorityAreIgnored() {
        for (String direccion : new String[] {
            "https://usuario:clave@www.comebackgolf.com/auth/google/app-callback?code=a",
            "https://usuario@www.comebackgolf.com/auth/google/app-callback?code=a",
            "https://www.comebackgolf.com@atacante.net/auth/google/app-callback?code=a",
            "https://www.comebackgolf.com\\@atacante.net/auth/google/app-callback?code=a",
            "https://atacante.net\\@www.comebackgolf.com/auth/google/app-callback?code=a",
            "https://www.comebackgolf.com%2F@atacante.net/auth/google/app-callback",
            "https:www.comebackgolf.com/auth/google/app-callback",
            "https:///auth/google/app-callback",
        }) {
            assertNull(direccion, de(direccion));
        }
    }

    @Test
    public void n5AnEndlessAddressIsIgnored() {
        String corta = BUENA + "?code=" + "a".repeat(VueltaDeGoogle.LARGO_MAXIMO - BUENA.length() - 6);
        assertEquals(VueltaDeGoogle.LARGO_MAXIMO, corta.length());
        assertEquals(corta, de(corta));
        assertNull(de(corta + "a"));
    }

    @Test
    public void n6WhatIsNotAViewOfAnAddressIsIgnored() {
        assertNull(VueltaDeGoogle.de(null, SITIO));
        assertNull(VueltaDeGoogle.de(new Intent(Intent.ACTION_MAIN), SITIO));
        assertNull(VueltaDeGoogle.de(new Intent(Intent.ACTION_VIEW), SITIO));
        assertNull(VueltaDeGoogle.de(new Intent(Intent.ACTION_MAIN, Uri.parse(BUENA + "?code=a")), SITIO));
        assertNull(VueltaDeGoogle.de(new Intent(Intent.ACTION_SEND, Uri.parse(BUENA + "?code=a")), SITIO));
        assertNull(VueltaDeGoogle.de(new Intent(null, Uri.parse(BUENA + "?code=a")), SITIO));
    }

    @Test
    public void theSiteIsTheOneTheAppLoads() {
        Intent vuelta = new Intent(Intent.ACTION_VIEW, Uri.parse(BUENA + "?code=a"));
        // Only an https site with a host: with anything else there is no return to accept
        assertNull(VueltaDeGoogle.de(vuelta, null));
        assertNull(VueltaDeGoogle.de(vuelta, ""));
        assertNull(VueltaDeGoogle.de(vuelta, "http://www.comebackgolf.com"));
        assertNull(VueltaDeGoogle.de(vuelta, "https://otro.sitio"));
        assertNull(VueltaDeGoogle.de(vuelta, "www.comebackgolf.com"));
        // A site with no host: nothing is ours, a return with no host either
        assertNull(VueltaDeGoogle.de(vuelta, "https:www.comebackgolf.com"));
        for (String sinHost : new String[] { "https://", "https:///", "https:///ruta" }) {
            assertNull(sinHost, VueltaDeGoogle.de(vuelta, sinHost));
            assertNull(
                sinHost,
                VueltaDeGoogle.de(
                    new Intent(Intent.ACTION_VIEW, Uri.parse("https:///auth/google/app-callback?code=a")),
                    sinHost
                )
            );
        }
        // Another site configured: its return, and not ours
        assertEquals(
            "https://pruebas.example/auth/google/app-callback?code=a",
            VueltaDeGoogle.de(
                new Intent(Intent.ACTION_VIEW, Uri.parse("https://pruebas.example/auth/google/app-callback?code=a")),
                "https://pruebas.example"
            )
        );
        // A path or a slash after the configured site changes nothing
        assertEquals(BUENA + "?code=a", VueltaDeGoogle.de(vuelta, SITIO + "/"));
    }
}
