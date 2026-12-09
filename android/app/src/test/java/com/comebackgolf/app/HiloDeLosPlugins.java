package com.comebackgolf.app;

import static org.junit.Assert.assertTrue;

import com.getcapacitor.Bridge;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Capacitor runs plugin calls on a thread of its own (Bridge.execute). What a test posts
 * there runs on that thread: these helpers wait for it, or hold it.
 */
final class HiloDeLosPlugins {

    private HiloDeLosPlugins() {}

    /** Waits until everything posted to the plugin thread so far has run. */
    static void drena(Bridge puente) {
        CountDownLatch hecho = new CountDownLatch(1);
        puente.execute(hecho::countDown);
        try {
            assertTrue("the plugin thread did not run", hecho.await(5, TimeUnit.SECONDS));
        } catch (InterruptedException interrumpido) {
            Thread.currentThread().interrupt();
            throw new AssertionError(interrumpido);
        }
    }

    /** Runs on the plugin thread, as a call from the page does, and waits for it. */
    static void enElHilo(Bridge puente, Runnable tarea) {
        puente.execute(tarea);
        drena(puente);
    }

    /** Holds the plugin thread until the returned latch is released. */
    static CountDownLatch detiene(Bridge puente) {
        CountDownLatch suelta = new CountDownLatch(1);
        puente.execute(() -> {
            try {
                suelta.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException interrumpido) {
                Thread.currentThread().interrupt();
            }
        });
        return suelta;
    }
}
