package com.comebackgolf.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/**
 * The fallback when no browser shows Custom Tabs: the default browser, by name, or
 * nothing. It reports whether it opened anything, and never throws: the plugins then
 * forget the trip and tell the page (AppleEnPestanaPluginTest, GoogleEnPestanaPluginTest).
 *
 *   D1  a default browser                          | the page, addressed to its package
 *   D2  no default (Android's chooser), or none    | nothing, on every Android version
 *   D3  the "default" is this app                  | nothing
 *   D4  Android refuses to start it                | nothing, no crash
 */
@RunWith(RobolectricTestRunner.class)
public class PestanaDelNavegadorTest {

    private static final Uri APPLE = Uri.parse("https://appleid.apple.com/auth/authorize?state=x");

    /** An activity that sees the test's packages and only records what it starts */
    private static Activity actividad() {
        Activity actividad = mock(Activity.class);
        when(actividad.getPackageManager()).thenReturn(RuntimeEnvironment.getApplication().getPackageManager());
        when(actividad.getPackageName()).thenReturn(RuntimeEnvironment.getApplication().getPackageName());
        return actividad;
    }

    @Test
    public void d1TheDefaultBrowserOpensItByName() {
        NavegadorPorDefecto.es("com.example.navegador");
        Activity actividad = actividad();

        assertTrue(PestanaDelNavegador.enElNavegador(actividad, APPLE));

        ArgumentCaptor<Intent> abierto = ArgumentCaptor.forClass(Intent.class);
        verify(actividad).startActivity(abierto.capture());
        assertEquals(Intent.ACTION_VIEW, abierto.getValue().getAction());
        assertEquals(APPLE, abierto.getValue().getData());
        assertTrue(abierto.getValue().hasCategory(Intent.CATEGORY_BROWSABLE));
        assertEquals("com.example.navegador", abierto.getValue().getPackage());
    }

    @Test
    public void d2WithNoDefaultBrowserNothingOpens() {
        // Android answers with its chooser when no browser is the default
        NavegadorPorDefecto.es("android", "com.android.internal.app.ResolverActivity");
        Activity actividad = actividad();

        assertFalse(PestanaDelNavegador.enElNavegador(actividad, APPLE));
        verify(actividad, never()).startActivity(any(Intent.class));
    }

    @Test
    public void d2WithNoBrowserAtAllNothingOpens() {
        Activity actividad = actividad();

        assertFalse(PestanaDelNavegador.enElNavegador(actividad, APPLE));
        verify(actividad, never()).startActivity(any(Intent.class));
    }

    @Test
    public void d3ThisAppIsNeverTheBrowser() {
        NavegadorPorDefecto.es(RuntimeEnvironment.getApplication().getPackageName());
        Activity actividad = actividad();

        assertFalse(PestanaDelNavegador.enElNavegador(actividad, APPLE));
        verify(actividad, never()).startActivity(any(Intent.class));
    }

    @Test
    public void d4AnyRefusalOfAndroidIsNothingOpened() {
        // A browser the system will not let the app start (a work profile, a policy, it
        // went away): no crash, and nothing opened
        NavegadorPorDefecto.es("com.example.navegador");
        for (RuntimeException rechazo : new RuntimeException[] {
            new ActivityNotFoundException("no browser"),
            new SecurityException("not allowed"),
            new IllegalStateException("any other"),
        }) {
            Activity actividad = actividad();
            doThrow(rechazo).when(actividad).startActivity(any(Intent.class));

            assertFalse(rechazo.toString(), PestanaDelNavegador.enElNavegador(actividad, APPLE));
        }
    }

    @Test
    public void theDefaultBrowserIsAskedWithAPageOfAnySite() {
        Intent pregunta = PestanaDelNavegador.cualquierWeb();
        assertEquals(Intent.ACTION_VIEW, pregunta.getAction());
        assertEquals("https://", pregunta.getDataString());
        assertTrue(pregunta.hasCategory(Intent.CATEGORY_BROWSABLE));
    }
}
