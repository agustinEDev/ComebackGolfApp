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
 *   S8   | each share                                        | a file of its own (another URI);
 *        |                                                  | only the last 3 kept (DECISIÓN)
 *   S9   | the host in capitals                              | taken; the text carries the
 *        |                                                  | link rebuilt from the site
 *   S10  | the chooser cannot open, or the file cannot be    | rejected «fallo», never a crash,
 *        | written                                           | and the next call is taken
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
            "https://u@www.comebackgolf.com/c/AbCdEfGhIjKlMnOpQrStUvWxYz012-_9",
            "https://www.comebackgolf.com/c/AbCdEfGhIjKlMnOpQrStUvWxYz012-_9#x",
            " " + URL,
            7,
            null,
        }) {
            assertNull(String.valueOf(url), PeticionDeCompartir.de(null, "Mira", url, SITIO));
        }
        assertNull(PeticionDeCompartir.de(null, "Mira", URL, null));
        assertNull(PeticionDeCompartir.de(null, "Mira", URL, "https://www.comebackgolf.com:8443"));
        assertNotNull(PeticionDeCompartir.de(null, "a".repeat(1000), URL, SITIO));
        // The limit counts code points, as iOS counts scalars: 👍🏽 is two
        assertNotNull(PeticionDeCompartir.de(null, "👍🏽".repeat(500), URL, SITIO));
        for (Object mensaje : new Object[] { "a".repeat(1001), "👍🏽".repeat(501), "", null, 7 }) {
            assertNull(String.valueOf(mensaje), PeticionDeCompartir.de(null, mensaje, URL, SITIO));
        }
    }

    @Test
    public void soloUnPngDeComoMucho3MegasEnBase64() {
        assertEquals(3 * 1024 * 1024, PeticionDeCompartir.TOPE_DE_LA_IMAGEN);
        String png = enBase64(PNG);
        for (Object imagen : new Object[] { 7, "", "no es base64!", png.substring(0, 4) + "!" + png.substring(4),
            png.substring(0, 4) + "\n" + png.substring(4), png.substring(1), enBase64("GIF89a".getBytes()), enBase64("GIF89a\0\0\0\0\0\0".getBytes()), enBase64(Arrays.copyOf(PNG, 7)) }) {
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
        assertTrue(imagen.toString(), imagen.toString().matches(
            "content://com\\.comebackgolf\\.app\\.fileprovider/compartir/comebackgolf-[0-9a-f-]{36}\\.png"));
        assertEquals(imagen, envio.getClipData().getItemAt(0).getUri());
        assertTrue((envio.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0);
        assertFalse((envio.getFlags() & Intent.FLAG_GRANT_WRITE_URI_PERMISSION) != 0);
        assertArrayEquals(PNG, Files.readAllBytes(new File(carpeta(), imagen.getLastPathSegment()).toPath()));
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
    public void elHostEnMayusculasValeYElEnlaceSeRehace() {
        PeticionDeCompartir hecha = PeticionDeCompartir.de(null, "Mira", "https://WWW.ComebackGolf.com/c/AbCdEfGhIjKlMnOpQrStUvWxYz012-_9", SITIO);
        assertEquals("Mira " + URL, hecha.texto);
    }

    @Test
    public void cadaCompartirSuFicheroYSoloSeGuardanLosTresUltimos() throws IOException {
        carpeta().mkdirs();
        for (int i = 0; i < 4; i++) {
            File viejo = new File(carpeta(), "viejo" + i + ".png");
            try (FileOutputStream salida = new FileOutputStream(viejo)) {
                salida.write(PNG);
            }
            viejo.setLastModified(1_000_000L * (i + 1));
        }

        Uri primera = comparte(llamada(enBase64(PNG), "Mira", URL)).<Intent>getParcelableExtra(Intent.EXTRA_INTENT).getParcelableExtra(Intent.EXTRA_STREAM);

        java.util.Set<String> quedan = new java.util.TreeSet<>(Arrays.asList(carpeta().list()));
        assertEquals(new java.util.TreeSet<>(Arrays.asList("viejo2.png", "viejo3.png", primera.getLastPathSegment())), quedan);
        controlador.pause().resume();
        Uri segunda = comparte(llamada(enBase64(PNG), "Mira", URL)).<Intent>getParcelableExtra(Intent.EXTRA_INTENT).getParcelableExtra(Intent.EXTRA_STREAM);
        assertFalse(primera.equals(segunda));
        assertEquals(3, carpeta().list().length);
    }

    @Test
    public void dosLlamadasSeguidasDesdeElHiloDelPluginSoloPreparanUna() throws InterruptedException {
        // As Capacitor calls it: off the main thread, the chooser not open yet
        PluginCall primera = llamada(enBase64(PNG), "Mira", URL);
        PluginCall segunda = llamada(enBase64(PNG), "Mira", URL);
        for (PluginCall call : new PluginCall[] { primera, segunda }) {
            Thread hilo = new Thread(() -> plugin.comparte(call));
            hilo.start();
            hilo.join();
        }
        ShadowLooper.idleMainLooper();

        assertEquals("compartido", resultado(primera));
        verify(segunda).reject(anyString(), org.mockito.ArgumentMatchers.eq("fallo"));
        assertEquals(1, carpeta().list().length);
    }

    @Test
    public void siLaPreparacionFallaElTurnoSeLibera() {
        PluginCall mala = llamada(enBase64(PNG), "Mira", "https://evil.example/c/AbCdEfGhIjKlMnOpQrStUvWxYz012-_9");
        comparte(mala);
        PluginCall buena = llamada(null, "Mira", URL);

        assertNotNull(comparte(buena));
        assertEquals("compartido", resultado(buena));
    }

    @Test
    public void conLaHojaAbiertaOtraConImagenNiSeEscribe() {
        comparte(llamada(enBase64(PNG), "Mira", URL));
        PluginCall segunda = llamada(enBase64(PNG), "Mira", URL);

        assertNull(comparte(segunda));

        verify(segunda).reject(anyString(), org.mockito.ArgumentMatchers.eq("fallo"));
        assertEquals(1, carpeta().list().length);
    }

    @Test
    public void siElSelectorNoSePuedeAbrirFallaSinRomperYSigue() {
        CompartirDelMovilPlugin espia = org.mockito.Mockito.spy(plugin);
        org.mockito.Mockito.doThrow(new android.content.ActivityNotFoundException("ninguna"))
            .when(espia).abreElSelector(any());
        PluginCall call = llamada(enBase64(PNG), "Mira", URL);

        espia.comparte(call);
        ShadowLooper.idleMainLooper();

        verify(call).reject(anyString(), org.mockito.ArgumentMatchers.eq("fallo"));
        verify(call, never()).resolve(any());
        PluginCall otra = llamada(null, "Mira", URL);
        assertNotNull(comparte(otra));
        assertEquals("compartido", resultado(otra));
    }

    @Test
    public void siElProveedorNoDaDireccionFallaSinRomper() {
        PluginCall call = llamada(enBase64(PNG), "Mira", URL);
        try (org.mockito.MockedStatic<androidx.core.content.FileProvider> proveedor =
            org.mockito.Mockito.mockStatic(androidx.core.content.FileProvider.class)) {
            proveedor
                .when(() -> androidx.core.content.FileProvider.getUriForFile(any(), anyString(), any(File.class)))
                .thenThrow(new IllegalArgumentException("fuera de sus carpetas"));

            assertNull(comparte(call));
        }

        verify(call).reject(anyString(), org.mockito.ArgumentMatchers.eq("fallo"));
        // The file it could not hand over is not left behind
        assertEquals(0, carpeta().list().length);
    }

    @Test
    public void siNoSePuedeEscribirFallaSinRomperYSigue() throws IOException {
        // Where the folder should be, a file: nothing can be written
        carpeta().delete();
        try (FileOutputStream salida = new FileOutputStream(carpeta())) {
            salida.write(1);
        }
        PluginCall call = llamada(enBase64(PNG), "Mira", URL);

        assertNull(comparte(call));

        verify(call).reject(anyString(), org.mockito.ArgumentMatchers.eq("fallo"));
        PluginCall otra = llamada(null, "Mira", URL);
        assertNotNull(comparte(otra));
    }

    @Test
    public void alArrancarSeBorraLoQueQuedo() throws IOException {
        File viejo = new File(carpeta(), "comebackgolf-viejo.png");
        carpeta().mkdirs();
        try (FileOutputStream salida = new FileOutputStream(viejo)) {
            salida.write(PNG);
        }

        Robolectric.buildActivity(MainActivity.class).setup();

        assertFalse(viejo.exists());
    }
}
