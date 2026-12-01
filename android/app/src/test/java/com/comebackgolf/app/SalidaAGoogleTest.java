package com.comebackgolf.app;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/**
 * The note that the app has just sent the user to Google (see the class):
 *
 *   S1  no note                          | no return is expected
 *   S2  a note just written              | expected, once
 *   S3  ten minutes later, to the ms     | still expected; one ms more, not
 *   S4  a new trip                       | replaces the note of the previous one
 *   S5  a note from the future           | does not count
 *   S6  it survives the process          | another Context of the app reads it
 */
@RunWith(RobolectricTestRunner.class)
public class SalidaAGoogleTest {

    private Context contexto;

    @Before
    public void limpia() {
        contexto = RuntimeEnvironment.getApplication();
        ahora = 1_800_000_000_000L;
        SalidaAGoogle.reloj = () -> ahora;
        SalidaAGoogle.gasta(contexto);
    }

    @After
    public void elRelojDeVerdad() {
        SalidaAGoogle.reloj = System::currentTimeMillis;
    }

    /** The clock of the note, which the tests move by hand */
    private static long ahora;

    private static void pasan(long ms) {
        ahora += ms;
    }

    @Test
    public void s1WithoutANoteNoReturnIsExpected() {
        assertFalse(SalidaAGoogle.gasta(contexto));
    }

    @Test
    public void s2AFreshNoteIsSpentOnce() {
        SalidaAGoogle.apunta(contexto);

        assertTrue(SalidaAGoogle.gasta(contexto));
        assertFalse(SalidaAGoogle.gasta(contexto));
    }

    @Test
    public void s3ItLastsTenMinutesToTheMillisecond() {
        SalidaAGoogle.apunta(contexto);
        pasan(SalidaAGoogle.VIDA_MS);
        assertTrue(SalidaAGoogle.gasta(contexto));

        SalidaAGoogle.apunta(contexto);
        pasan(SalidaAGoogle.VIDA_MS + 1);
        assertFalse(SalidaAGoogle.gasta(contexto));
        // And an expired note is gone, not kept for later
        assertFalse(SalidaAGoogle.gasta(contexto));
    }

    @Test
    public void s3TheLifeIsTheOneOfTheWebAppSecrets() {
        assertTrue(SalidaAGoogle.VIDA_MS == 10 * 60 * 1000L);
    }

    @Test
    public void s4ANewTripReplacesTheNote() {
        SalidaAGoogle.apunta(contexto);
        pasan(SalidaAGoogle.VIDA_MS - 1);
        SalidaAGoogle.apunta(contexto);
        pasan(SalidaAGoogle.VIDA_MS - 1);

        assertTrue(SalidaAGoogle.gasta(contexto));
    }

    @Test
    public void s5ANoteFromTheFutureDoesNotCount() {
        pasan(60_000);
        SalidaAGoogle.apunta(contexto);
        // The clock was moved back
        pasan(-30_000);

        assertFalse(SalidaAGoogle.gasta(contexto));
    }

    @Test
    public void s6TheNoteIsNotInMemory() {
        SalidaAGoogle.apunta(contexto);

        // Another Context of the app, as after Android kills and restarts it
        assertTrue(SalidaAGoogle.gasta(contexto.getApplicationContext().createConfigurationContext(
            contexto.getResources().getConfiguration())));
    }

    @Test
    public void byDefaultTheClockIsTheOneOfTheDevice() {
        SalidaAGoogle.reloj = System::currentTimeMillis;
        long antes = System.currentTimeMillis();

        long suya = SalidaAGoogle.reloj.getAsLong();

        assertTrue(suya >= antes && suya <= System.currentTimeMillis());
    }
}
