package com.comebackgolf.app;

import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import androidx.core.content.FileProvider;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The system share sheet with the image of a share (app 1.3, web ADR-021), with the name
 * the web app uses (`globalThis.Capacitor.Plugins.CompartirDelMovil`), as on iOS:
 * `comparte({imagen?, mensaje, url})`, checked by PeticionDeCompartir.
 *
 * The chooser gets an ACTION_SEND with «message link» and, if any, the PNG through the
 * FileProvider (not exported), readable only by the app the person picks, for as long as
 * it needs it. Android does not say whether something was shared: once the chooser opens
 * the answer is `{resultado: "compartido"}`. One chooser at a time, until the app is back
 * in front. Anything else is rejected with `fallo`, and the web app offers the link.
 *
 * Each share writes a file of its own (another address each time), off the main thread;
 * only the last three stay in the app's own cache (DECISIÓN), and none past a start:
 * Android does not say when the app picked has finished reading it (WhatsApp reads it
 * when the message is sent), and removing it on coming back could cut a share in
 * progress. Nothing fails with a crash: a chooser that cannot open, or a file that
 * cannot be written, is `fallo`.
 * Nothing it handles is logged.
 */
@CapacitorPlugin(name = "CompartirDelMovil")
public class CompartirDelMovilPlugin extends Plugin {

    static final String CARPETA = "compartir";

    /** The files kept, the new one included: one of its own per share (DECISIÓN) */
    static final int CONSERVADOS = 3;

    /**
     * The turn: taken before the file is written and kept until the app is back in front
     * after the chooser, or given back if anything fails first. One share at a time, also
     * for two calls in a row on the plugin's thread before the chooser opens
     */
    private final AtomicBoolean ocupado = new AtomicBoolean();

    @Override
    public void load() {
        conservaLosUltimos(new File(getContext().getCacheDir(), CARPETA), 0);
    }

    /** On the plugin's thread: checked and written here; the chooser opens on the main one */
    @PluginMethod
    public void comparte(PluginCall call) {
        PeticionDeCompartir peticion = PeticionDeCompartir.de(
            call.getData().opt("imagen"),
            call.getData().opt("mensaje"),
            call.getData().opt("url"),
            getBridge().getServerUrl()
        );
        if (peticion == null || !ocupado.compareAndSet(false, true)) {
            falla(call);
            return;
        }
        Uri imagen = null;
        if (peticion.imagen != null) {
            imagen = guarda(getContext(), peticion.imagen);
            if (imagen == null) {
                ocupado.set(false);
                falla(call);
                return;
            }
        }
        Uri laImagen = imagen;
        getActivity().runOnUiThread(() -> abre(call, peticion, laImagen));
    }

    private void abre(PluginCall call, PeticionDeCompartir peticion, Uri imagen) {
        Intent envio = new Intent(Intent.ACTION_SEND);
        envio.putExtra(Intent.EXTRA_TEXT, peticion.texto);
        if (imagen == null) {
            envio.setType("text/plain");
        } else {
            envio.setType("image/png");
            envio.putExtra(Intent.EXTRA_STREAM, imagen);
            envio.setClipData(ClipData.newRawUri("", imagen));
            envio.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
        try {
            abreElSelector(Intent.createChooser(envio, null));
        } catch (RuntimeException sinSelector) {
            // No app to pick, or anything else: never a crash, and the turn given back
            ocupado.set(false);
            falla(call);
            return;
        }
        JSObject respuesta = new JSObject();
        respuesta.put("resultado", "compartido");
        call.resolve(respuesta);
    }

    /** The chooser, on the main thread */
    void abreElSelector(Intent hoja) {
        getActivity().startActivity(hoja);
    }

    /** Back in front: the chooser is gone, and so is the turn */
    @Override
    protected void handleOnResume() {
        super.handleOnResume();
        ocupado.set(false);
    }

    private static void falla(PluginCall call) {
        call.reject("Nothing was shared", "fallo");
    }

    /**
     * The PNG in a file of its own (each share, another address) in the cache's folder,
     * keeping only the last ones, as a content address of the provider; null if it cannot
     */
    private static Uri guarda(Context contexto, byte[] png) {
        File carpeta = new File(contexto.getCacheDir(), CARPETA);
        conservaLosUltimos(carpeta, CONSERVADOS - 1);
        if (!carpeta.mkdirs() && !carpeta.isDirectory()) {
            return null;
        }
        File fichero = new File(carpeta, "comebackgolf-" + UUID.randomUUID() + ".png");
        try (FileOutputStream salida = new FileOutputStream(fichero)) {
            salida.write(png);
            return FileProvider.getUriForFile(contexto, contexto.getPackageName() + ".fileprovider", fichero);
        } catch (IOException | RuntimeException e) {
            fichero.delete();
            return null;
        }
    }

    /** Removes all but the newest `cuantos` files an earlier share left */
    private static void conservaLosUltimos(File carpeta, int cuantos) {
        File[] dentro = carpeta.listFiles();
        if (dentro == null) {
            return;
        }
        Arrays.sort(dentro, Comparator.comparingLong(File::lastModified).reversed().thenComparing(File::getName));
        for (int i = cuantos; i < dentro.length; i++) {
            dentro[i].delete();
        }
    }
}
