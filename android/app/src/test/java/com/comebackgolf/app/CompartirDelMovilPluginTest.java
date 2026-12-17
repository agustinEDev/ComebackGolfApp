package com.comebackgolf.app;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.util.Base64;
import com.getcapacitor.JSObject;
import com.getcapacitor.PluginCall;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowWebView;

/**
 * The native share sheet (app 1.3, web ADR-020): `comparte({imagen?, mensaje, url})`, the
 * web app's contract (web `compartirDelMovil.js`).
 *
 *   case | call                                             | result
 *   -----|--------------------------------------------------|------------------------------
 *   S1   | PNG in base64, message, the link of a share       | the chooser with ACTION_SEND
 *        |                                                  | image/png, the file through the
 *        |                                                  | FileProvider, read permission,
 *        |                                                  | «message link»; {compartido}
 *   S2   | no image (absent or null)                         | text/plain, «message link»
 *   S3   | url, message or image not what the web sends     | rejected «fallo», no chooser
 *   S4   | a second call while the chooser is open           | rejected «fallo»
 *   S5   | the app back in front                             | a new call is taken
 *   S6   | what an earlier share left in the cache           | removed (at start and before
 *        |                                                  | each share)
 *   S7   | Android cannot tell a cancelled chooser           | {compartido} once it opens
 */
@RunWith(RobolectricTestRunner.class)
@Config(shadows = ShadowServiceWorkerController.class)
public class CompartirDelMovilPluginTest {

    private static final String URL = "https://www.comebackgolf.com/c/AbCdEfGhIjKlMnOpQrStUvWxYz012-_9";
    private static final String SITIO = "https://www.comebackgolf.com";
    private static final byte[] PNG = { (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x01 };

    private ActivityController<MainActivity> controlador;
    private CompartirDelMovilPlugin plugin;

    @Before
    public void abreLaApp() throws ReflectiveOperationException {
        // FileProvider keeps its roots in a static cache; each Robolectric test has another
        // temporary folder, so the roots of the first test would not match the next ones
        java.lang.reflect.Field cache = androidx.core.content.FileProvider.class.getDeclaredField("sCache");
        cache.setAccessible(true);
        ((java.util.Map<?, ?>) cache.get(null)).clear();
        PackageInfo webView = new PackageInfo();
        webView.packageName = "com.google.android.webview";
        webView.versionName = "140.0.0.0";
        ShadowWebView.setCurrentWebViewPackage(webView);
        controlador = Robolectric.buildActivity(MainActivity.class).setup();
        plugin = (CompartirDelMovilPlugin) controlador.get().getBridge().getPlugin("CompartirDelMovil").getInstance();
    }

    private static String enBase64(byte[] bytes) {
        return Base64.encodeToString(bytes, Base64.NO_WRAP);
    }

    private static PluginCall llamada(Object imagen, Object mensaje, Object url) {
        JSObject datos = new JSObject();
        try {
            if (imagen != null) {
                datos.put("imagen", imagen);
            }
            datos.put("mensaje", mensaje);
            datos.put("url", url);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        PluginCall call = mock(PluginCall.class);
        when(call.getData()).thenReturn(datos);
        return call;
    }

    private Intent comparte(PluginCall call) {
        plugin.comparte(call);
        ShadowLooper.idleMainLooper();
        return org.robolectric.Shadows.shadowOf(controlador.get()).getNextStartedActivity();
    }

    private static String resultado(PluginCall call) {
        ArgumentCaptor<JSObject> datos = ArgumentCaptor.forClass(JSObject.class);
        verify(call).resolve(datos.capture());
        return datos.getValue().getString("resultado");
    }

    private static File carpeta() {
        return new File(RuntimeEnvironment.getApplication().getCacheDir(), "compartir");
    }

    @Test
    public void laPeticionSoloConLoQueMandaLaWeb() {
        PeticionDeCompartir hecha = PeticionDeCompartir.de(enBase64(PNG), "Mira", URL, SITIO);
        assertArrayEquals(PNG, hecha.imagen);
        assertEquals("Mira " + URL, hecha.texto);
        assertNull(PeticionDeCompartir.de(null, "Mira", URL, SITIO).imagen);
        assertNull(PeticionDeCompartir.de(JSONObject.NULL, "Mira", URL, SITIO).imagen);
        for (Object url : new Object[] {
            "http://www.comebackgolf.com/c/AbCdEfGhIjKlMnOpQrStUvWxYz012-_9",
            "https://evil.example/c/AbCdEfGhIjKlMnOpQrStUvWxYz012-_9",
            "https://www.comebackgolf.com/c/AbCdEfGhIjKlMnOpQrStUvWxYz012-_",
            "https://www.comebackgolf.com/c/AbCdEfGhIjKlMnOpQrStUvWxYz012-_9/",
            "https://www.comebackgolf.com/c/AbCdEfGhIjKlMnOpQrStUvWxYz012-_9?x=1",
            "https://www.comebackgolf.com/i/AbCdEfGhIjKlMnOpQrSt-_.AbCdEfGhIjKlMnOpQrSt-_",
            "https://www.comebackgolf.com:443/c/AbCdEfGhIjKlMnOpQrStUvWxYz012-_9",
            " " + URL,
            7,
            null,
        }) {
            assertNull(String.valueOf(url), PeticionDeCompartir.de(null, "Mira", url, SITIO));
        }
        assertNull(PeticionDeCompartir.de(null, "Mira", URL, null));
        assertNull(PeticionDeCompartir.de(null, "Mira", URL, "https://www.comebackgolf.com:8443"));
        assertNotNull(PeticionDeCompartir.de(null, "a".repeat(1000), URL, SITIO));
        for (Object mensaje : new Object[] { "a".repeat(1001), "", null, 7 }) {
            assertNull(String.valueOf(mensaje), PeticionDeCompartir.de(null, mensaje, URL, SITIO));
        }
    }

    @Test
    public void soloUnPngDeComoMucho3MegasEnBase64() {
        assertEquals(3 * 1024 * 1024, PeticionDeCompartir.TOPE_DE_LA_IMAGEN);
        for (Object imagen : new Object[] { 7, "", "no es base64!", enBase64("GIF89a".getBytes()), enBase64("GIF89a\0\0\0\0\0\0".getBytes()), enBase64(Arrays.copyOf(PNG, 7)) }) {
            assertNull(String.valueOf(imagen), PeticionDeCompartir.de(imagen, "Mira", URL, SITIO));
        }
        byte[] justa = Arrays.copyOf(PNG, PeticionDeCompartir.TOPE_DE_LA_IMAGEN);
        assertEquals(PeticionDeCompartir.TOPE_DE_LA_IMAGEN, PeticionDeCompartir.de(enBase64(justa), "Mira", URL, SITIO).imagen.length);
        byte[] grande = Arrays.copyOf(PNG, PeticionDeCompartir.TOPE_DE_LA_IMAGEN + 1);
        assertNull(PeticionDeCompartir.de(enBase64(grande), "Mira", URL, SITIO));
    }

    @Test
    public void conImagenElSelectorConLaPngPorElFileProviderYElTexto() throws IOException {
        PluginCall call = llamada(enBase64(PNG), "Mira", URL);

        Intent hoja = comparte(call);

        assertEquals(Intent.ACTION_CHOOSER, hoja.getAction());
        Intent envio = hoja.getParcelableExtra(Intent.EXTRA_INTENT);
        assertEquals(Intent.ACTION_SEND, envio.getAction());
        assertEquals("image/png", envio.getType());
        assertEquals("Mira " + URL, envio.getStringExtra(Intent.EXTRA_TEXT));
        Uri imagen = envio.getParcelableExtra(Intent.EXTRA_STREAM);
        assertEquals("content://com.comebackgolf.app.fileprovider/compartir/comebackgolf.png", imagen.toString());
        assertEquals(imagen, envio.getClipData().getItemAt(0).getUri());
        assertTrue((envio.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0);
        assertFalse((envio.getFlags() & Intent.FLAG_GRANT_WRITE_URI_PERMISSION) != 0);
        assertArrayEquals(PNG, Files.readAllBytes(new File(carpeta(), "comebackgolf.png").toPath()));
        assertEquals("compartido", resultado(call));
    }

    @Test
    public void sinImagenSoloElTexto() {
        PluginCall call = llamada(JSONObject.NULL, "Mira", URL);

        Intent envio = comparte(call).getParcelableExtra(Intent.EXTRA_INTENT);

        assertEquals("text/plain", envio.getType());
        assertEquals("Mira " + URL, envio.getStringExtra(Intent.EXTRA_TEXT));
        assertNull(envio.getParcelableExtra(Intent.EXTRA_STREAM));
        assertEquals("compartido", resultado(call));
    }

    @Test
    public void loQueNoMandaLaWebFallaSinSelector() {
        PluginCall call = llamada(null, "Mira", "https://evil.example/c/AbCdEfGhIjKlMnOpQrStUvWxYz012-_9");

        assertNull(comparte(call));

        verify(call).reject(anyString(), org.mockito.ArgumentMatchers.eq("fallo"));
        verify(call, never()).resolve(any());
    }

    @Test
    public void unaHojaALaVezHastaQueLaAppVuelve() {
        comparte(llamada(null, "Mira", URL));
        PluginCall segunda = llamada(null, "Mira", URL);

        assertNull(comparte(segunda));
        verify(segunda).reject(anyString(), org.mockito.ArgumentMatchers.eq("fallo"));

        controlador.pause().resume();
        PluginCall tercera = llamada(null, "Mira", URL);
        assertNotNull(comparte(tercera));
        assertEquals("compartido", resultado(tercera));
    }

    @Test
    public void loQueDejoOtraVezSeBorraAntesDeCompartir() throws IOException {
        File viejo = new File(carpeta(), "viejo.png");
        carpeta().mkdirs();
        try (FileOutputStream salida = new FileOutputStream(viejo)) {
            salida.write(PNG);
        }

        comparte(llamada(enBase64(PNG), "Mira", URL));

        assertFalse(viejo.exists());
        assertTrue(new File(carpeta(), "comebackgolf.png").exists());
    }

    @Test
    public void alArrancarSeBorraLoQueQuedo() throws IOException {
        File viejo = new File(carpeta(), "comebackgolf.png");
        carpeta().mkdirs();
        try (FileOutputStream salida = new FileOutputStream(viejo)) {
            salida.write(PNG);
        }

        Robolectric.buildActivity(MainActivity.class).setup();

        assertFalse(viejo.exists());
    }
}
