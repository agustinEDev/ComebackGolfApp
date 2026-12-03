package com.comebackgolf.app;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

/**
 * The default-browser fallback reports whether it opened anything, and never throws:
 * the plugins then forget the trip and tell the page (AppleEnPestanaPluginTest,
 * GoogleEnPestanaPluginTest).
 */
@RunWith(RobolectricTestRunner.class)
public class PestanaDelNavegadorTest {

    private static final Uri APPLE = Uri.parse("https://appleid.apple.com/auth/authorize?state=x");

    @Test
    public void whenTheBrowserOpensItSaysSo() {
        Activity actividad = mock(Activity.class);

        assertTrue(PestanaDelNavegador.enElNavegador(actividad, APPLE));
        verify(actividad).startActivity(any(Intent.class));
    }

    @Test
    public void anyRefusalOfAndroidIsNothingOpened() {
        // No browser, or one the system will not let the app start (a work profile, a
        // policy): no crash, and nothing opened
        for (RuntimeException rechazo : new RuntimeException[] {
            new ActivityNotFoundException("no browser"),
            new SecurityException("not allowed"),
            new IllegalStateException("any other"),
        }) {
            Activity actividad = mock(Activity.class);
            doThrow(rechazo).when(actividad).startActivity(any(Intent.class));

            assertFalse(rechazo.toString(), PestanaDelNavegador.enElNavegador(actividad, APPLE));
        }
    }
}
