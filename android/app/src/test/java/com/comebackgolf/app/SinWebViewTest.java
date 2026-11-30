package com.comebackgolf.app;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;

/**
 * Without a working system WebView, inflating the bridge layout throws: Capacitor
 * shows its «no WebView» screen and creates no bridge. The app must keep that screen
 * instead of crashing on the missing bridge.
 */
@RunWith(RobolectricTestRunner.class)
public class SinWebViewTest {

    /** MainActivity on a device whose WebView cannot be created. */
    public static class SinWebView extends MainActivity {
        @Override
        public void setContentView(int layout) {
            if (layout == com.getcapacitor.android.R.layout.capacitor_bridge_layout_main) {
                throw new RuntimeException("No WebView on this device");
            }
            super.setContentView(layout);
        }
    }

    @Test
    public void withoutAWebViewTheNoWebViewScreenStays() {
        SinWebView actividad = Robolectric.buildActivity(SinWebView.class).setup().get();

        assertNull(actividad.getBridge());
        assertNotNull(actividad.findViewById(android.R.id.content));
        assertFalse(actividad.isFinishing());
    }
}
