package com.comebackgolf.app;

import static org.mockito.Mockito.mock;

import android.webkit.ServiceWorkerController;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

/**
 * Robolectric has no WebView provider, and the Capacitor bridge asks for the
 * ServiceWorkerController when it starts. A mock is enough: the tests do not load
 * any page.
 */
@Implements(ServiceWorkerController.class)
public class ShadowServiceWorkerController {

    private static final ServiceWorkerController CONTROLADOR = mock(ServiceWorkerController.class);

    @Implementation
    protected static ServiceWorkerController getInstance() {
        return CONTROLADOR;
    }
}
