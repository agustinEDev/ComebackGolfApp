package com.comebackgolf.app;

import android.content.ActivityNotFoundException;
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

/**
 * The system share sheet with the image of a share (app 1.3, web ADR-020), with the name
 * the web app uses (`globalThis.Capacitor.Plugins.CompartirDelMovil`), as on iOS:
 * `comparte({imagen?, mensaje, url})`, checked by PeticionDeCompartir.
 *
 * The chooser gets an ACTION_SEND with «message link» and, if any, the PNG through the
 * FileProvider (not exported), readable only by the app the person picks, for as long as
 * it needs it. Android does not say whether something was shared: once the chooser opens
 * the answer is `{resultado: "compartido"}`. One chooser at a time, until the app is back
 * in front. Anything else is rejected with `fallo`, and the web app offers the link.
 *
 * The file stays in the app's own cache until the next share or the next start: Android
 * does not say when the app picked has finished reading it (WhatsApp reads it when the
 * message is sent), and removing it on coming back could cut a share in progress.
 * Nothing it handles is logged.
 */
@CapacitorPlugin(name = "CompartirDelMovil")
public class CompartirDelMovilPlugin extends Plugin {

    static final String CARPETA = "compartir";
    static final String FICHERO = "comebackgolf.png";

    /** A chooser is open: one at a time. Only touched on the main thread */
    private boolean abierta;

    @Override
    public void load() {
        vacia(new File(getContext().getCacheDir(), CARPETA));
    }

    @PluginMethod
    public void comparte(PluginCall call) {
        PeticionDeCompartir peticion = PeticionDeCompartir.de(
            call.getData().opt("imagen"),
            call.getData().opt("mensaje"),
            call.getData().opt("url"),
            getBridge().getServerUrl()
        );
        if (peticion == null) {
            falla(call);
            return;
        }
        getActivity().runOnUiThread(() -> abre(call, peticion));
    }

    private void abre(PluginCall call, PeticionDeCompartir peticion) {
        if (abierta) {
            falla(call);
            return;
        }
        Intent envio = new Intent(Intent.ACTION_SEND);
        envio.putExtra(Intent.EXTRA_TEXT, peticion.texto);
        if (peticion.imagen == null) {
            envio.setType("text/plain");
        } else {
            Uri imagen = guarda(getContext(), peticion.imagen);
            if (imagen == null) {
                falla(call);
                return;
            }
            envio.setType("image/png");
            envio.putExtra(Intent.EXTRA_STREAM, imagen);
            envio.setClipData(ClipData.newRawUri("", imagen));
            envio.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
        try {
            getActivity().startActivity(Intent.createChooser(envio, null));
        } catch (ActivityNotFoundException sinApps) {
            falla(call);
            return;
        }
        abierta = true;
        JSObject respuesta = new JSObject();
        respuesta.put("resultado", "compartido");
        call.resolve(respuesta);
    }

    /** Back in front: the chooser is gone */
    @Override
    protected void handleOnResume() {
        super.handleOnResume();
        abierta = false;
    }

    private static void falla(PluginCall call) {
        call.reject("Nothing was shared", "fallo");
    }

    /** The PNG in the cache's own folder, emptied first, as a content address of the provider */
    private static Uri guarda(Context contexto, byte[] png) {
        File carpeta = new File(contexto.getCacheDir(), CARPETA);
        vacia(carpeta);
        if (!carpeta.mkdirs() && !carpeta.isDirectory()) {
            return null;
        }
        File fichero = new File(carpeta, FICHERO);
        try (FileOutputStream salida = new FileOutputStream(fichero)) {
            salida.write(png);
        } catch (IOException e) {
            return null;
        }
        return FileProvider.getUriForFile(contexto, contexto.getPackageName() + ".fileprovider", fichero);
    }

    /** Whatever an earlier share left */
    private static void vacia(File carpeta) {
        File[] dentro = carpeta.listFiles();
        if (dentro == null) {
            return;
        }
        for (File fichero : dentro) {
            //noinspection ResultOfMethodCallIgnored
            fichero.delete();
        }
    }
}
