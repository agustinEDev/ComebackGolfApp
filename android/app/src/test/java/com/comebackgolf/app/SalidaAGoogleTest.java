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
 *   S7  a return with another `state`    | not its return: the note stays for its own
 *   S8  a return with no `state`         | only spends a note written with none
 */
@RunWith(RobolectricTestRunner.class)
public class SalidaAGoogleTest {

    private static final String ESTADO = "login:0123456789abcdef0123456789abcdef.app";

    private Context contexto;

    @Before
    public void limpia() {
        contexto = RuntimeEnvironment.getApplication();
        ahora = 1_800_000_000_000L;
        SalidaAGoogle.reloj = () -> ahora;
        SalidaAGoogle.olvida(contexto);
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
        assertFalse(SalidaAGoogle.gasta(contexto, ESTADO));
    }

    @Test
    public void s2AFreshNoteIsSpentOnce() {
        SalidaAGoogle.apunta(contexto, ESTADO);

        assertTrue(SalidaAGoogle.gasta(contexto, ESTADO));
        assertFalse(SalidaAGoogle.gasta(contexto, ESTADO));
    }

    @Test
    public void s3ItLastsTenMinutesToTheMillisecond() {
        SalidaAGoogle.apunta(contexto, ESTADO);
        pasan(SalidaAGoogle.VIDA_MS);
        assertTrue(SalidaAGoogle.gasta(contexto, ESTADO));

        SalidaAGoogle.apunta(contexto, ESTADO);
        pasan(SalidaAGoogle.VIDA_MS + 1);
        assertFalse(SalidaAGoogle.gasta(contexto, ESTADO));
        // And an expired note is gone, not kept for later
        assertFalse(SalidaAGoogle.gasta(contexto, ESTADO));
    }

    @Test
    public void s3TheLifeIsTheOneOfTheWebAppSecrets() {
        assertTrue(SalidaAGoogle.VIDA_MS == 10 * 60 * 1000L);
    }

    @Test
    public void s4ANewTripReplacesTheNote() {
        SalidaAGoogle.apunta(contexto, ESTADO);
        pasan(SalidaAGoogle.VIDA_MS - 1);
        SalidaAGoogle.apunta(contexto, ESTADO);
        pasan(SalidaAGoogle.VIDA_MS - 1);

        assertTrue(SalidaAGoogle.gasta(contexto, ESTADO));
    }

    @Test
    public void s5ANoteFromTheFutureDoesNotCount() {
        pasan(60_000);
        SalidaAGoogle.apunta(contexto, ESTADO);
        // The clock was moved back
        pasan(-30_000);

        assertFalse(SalidaAGoogle.gasta(contexto, ESTADO));
    }

    @Test
    public void s6TheNoteIsNotInMemory() {
        SalidaAGoogle.apunta(contexto, ESTADO);

        // Another Context of the app, as after Android kills and restarts it
        assertTrue(
            SalidaAGoogle.gasta(
                contexto.getApplicationContext().createConfigurationContext(contexto.getResources().getConfiguration()),
                ESTADO
            )
        );
    }

    @Test
    public void byDefaultTheClockIsTheOneOfTheDevice() {
        SalidaAGoogle.reloj = System::currentTimeMillis;
        long antes = System.currentTimeMillis();

        long suya = SalidaAGoogle.reloj.getAsLong();

        assertTrue(suya >= antes && suya <= System.currentTimeMillis());
    }

    @Test
    public void s7AReturnWithAnotherStateLeavesTheNoteForItsOwn() {
        // A late return from an earlier attempt, or any link sent meanwhile
        SalidaAGoogle.apunta(contexto, ESTADO);

        assertFalse(SalidaAGoogle.gasta(contexto, "login:ffffffffffffffffffffffffffffffff.app"));
        assertFalse(SalidaAGoogle.gasta(contexto, ESTADO + "x"));
        assertFalse(SalidaAGoogle.gasta(contexto, ""));
        assertFalse(SalidaAGoogle.gasta(contexto, null));

        // The one that is its return still gets in, once
        assertTrue(SalidaAGoogle.gasta(contexto, ESTADO));
        assertFalse(SalidaAGoogle.gasta(contexto, ESTADO));
    }

    @Test
    public void s7ANewTripReplacesTheStateToo() {
        SalidaAGoogle.apunta(contexto, "login:11111111111111111111111111111111.app");
        SalidaAGoogle.apunta(contexto, ESTADO);

        assertFalse(SalidaAGoogle.gasta(contexto, "login:11111111111111111111111111111111.app"));
        assertTrue(SalidaAGoogle.gasta(contexto, ESTADO));
    }

    @Test
    public void s7AnExpiredNoteIsRemovedWhateverTheStateOfTheReturn() {
        SalidaAGoogle.apunta(contexto, ESTADO);
        pasan(SalidaAGoogle.VIDA_MS + 1);

        assertFalse(SalidaAGoogle.gasta(contexto, "otro"));
        pasan(-SalidaAGoogle.VIDA_MS);

        // It was removed, not kept: with the clock back it is not there
        assertFalse(SalidaAGoogle.gasta(contexto, ESTADO));
    }

    @Test
    public void s8WithoutAStateOnlyANoteWrittenWithNoneIsSpent() {
        SalidaAGoogle.apunta(contexto, null);
        assertFalse(SalidaAGoogle.gasta(contexto, ESTADO));
        assertTrue(SalidaAGoogle.gasta(contexto, null));

        // No note at all: a return with no state is not expected either
        assertFalse(SalidaAGoogle.gasta(contexto, null));
    }

    @Test
    public void forgettingRemovesTheNote() {
        SalidaAGoogle.apunta(contexto, ESTADO);

        SalidaAGoogle.olvida(contexto);

        assertFalse(SalidaAGoogle.gasta(contexto, ESTADO));
    }

    @Test
    public void nothingOfTheSignInStaysOnDiskOnceTheNoteIsGone() {
        // Spent, expired or forgotten: neither the time nor the state is left behind
        for (Runnable acabar : new Runnable[] {
            () -> SalidaAGoogle.gasta(contexto, ESTADO),
            () -> {
                pasan(SalidaAGoogle.VIDA_MS + 1);
                SalidaAGoogle.gasta(contexto, ESTADO);
            },
            () -> SalidaAGoogle.olvida(contexto),
        }) {
            SalidaAGoogle.apunta(contexto, ESTADO);
            assertFalse(contexto.getSharedPreferences("google_sign_in", Context.MODE_PRIVATE).getAll().isEmpty());

            acabar.run();

            assertTrue(contexto.getSharedPreferences("google_sign_in", Context.MODE_PRIVATE).getAll().isEmpty());
        }
    }
}
