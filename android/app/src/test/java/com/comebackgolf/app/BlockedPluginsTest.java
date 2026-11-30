package com.comebackgolf.app;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.getcapacitor.PluginCall;
import java.util.function.Consumer;
import org.junit.Test;

/** Every method of the blocking plugins rejects the call and resolves nothing. */
public class BlockedPluginsTest {

    private static void rechaza(Consumer<PluginCall> metodo) {
        PluginCall call = mock(PluginCall.class);
        metodo.accept(call);
        verify(call).unavailable(anyString());
        verify(call, never()).resolve();
        verify(call, never()).resolve(org.mockito.ArgumentMatchers.any());
    }

    @Test
    public void everyHttpMethodIsRejected() {
        BlockedHttpPlugin plugin = new BlockedHttpPlugin();
        rechaza(plugin::request);
        rechaza(plugin::get);
        rechaza(plugin::post);
        rechaza(plugin::put);
        rechaza(plugin::patch);
        rechaza(plugin::delete);
    }

    @Test
    public void everyWebViewMethodIsRejected() {
        BlockedWebViewPlugin plugin = new BlockedWebViewPlugin();
        rechaza(plugin::setServerAssetPath);
        rechaza(plugin::setServerBasePath);
        rechaza(plugin::getServerBasePath);
        rechaza(plugin::persistServerBasePath);
    }

    @Test
    public void everyCookiesMethodIsRejected() {
        BlockedCookiesPlugin plugin = new BlockedCookiesPlugin();
        rechaza(plugin::getCookies);
        rechaza(plugin::setCookie);
        rechaza(plugin::deleteCookie);
        rechaza(plugin::clearCookies);
        rechaza(plugin::clearAllCookies);
    }
}
