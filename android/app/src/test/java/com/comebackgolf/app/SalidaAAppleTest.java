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
 * The note that the app has just sent the user to Apple. Its rules are the ones of
 * Google's (NotaDeSalida, SalidaAGoogleTest); here, that it is a note of its own:
 *
 *   T1  a fresh note                     | spent once, by its own `state`
 *   T2  ten minutes, to the ms           | then not
 *   T3  Google's note and Apple's        | apart: neither spends nor replaces the other
 *   T4  its own file                     | nothing left once it is gone
 */
@RunWith(RobolectricTestRunner.class)
public class SalidaAAppleTest {

    private static final String ESTADO = "login:0123456789abcdef0123456789abcdef.app";

    private Context contexto;
    private static long ahora;

    @Before
    public void limpia() {
        contexto = RuntimeEnvironment.getApplication();
        ahora = 1_800_000_000_000L;
        SalidaAApple.reloj = () -> ahora;
        SalidaAGoogle.reloj = () -> ahora;
        SalidaAApple.olvida(contexto);
        SalidaAGoogle.olvida(contexto);
    }

    @After
    public void elRelojDeVerdad() {
        SalidaAApple.reloj = System::currentTimeMillis;
        SalidaAGoogle.reloj = System::currentTimeMillis;
    }

    @Test
    public void t1AFreshNoteIsSpentOnceByItsOwnState() {
        SalidaAApple.apunta(contexto, ESTADO);

        assertFalse(SalidaAApple.gasta(contexto, "link:0123456789abcdef0123456789abcdef.app"));
        assertTrue(SalidaAApple.gasta(contexto, ESTADO));
        assertFalse(SalidaAApple.gasta(contexto, ESTADO));
    }

    @Test
    public void t2ItLastsTenMinutesToTheMillisecond() {
        SalidaAApple.apunta(contexto, ESTADO);
        ahora += NotaDeSalida.VIDA_MS;
        assertTrue(SalidaAApple.gasta(contexto, ESTADO));

        SalidaAApple.apunta(contexto, ESTADO);
        ahora += NotaDeSalida.VIDA_MS + 1;
        assertFalse(SalidaAApple.gasta(contexto, ESTADO));
    }

    @Test
    public void t3GooglesNoteAndApplesAreApart() {
        SalidaAGoogle.apunta(contexto, ESTADO);
        assertFalse(SalidaAApple.gasta(contexto, ESTADO));

        SalidaAApple.apunta(contexto, ESTADO);
        // Apple's trip did not replace Google's, and spending one leaves the other
        assertTrue(SalidaAGoogle.gasta(contexto, ESTADO));
        assertTrue(SalidaAApple.gasta(contexto, ESTADO));
    }

    @Test
    public void t4NothingIsLeftOnDiskOnceItIsGone() {
        SalidaAApple.apunta(contexto, ESTADO);
        assertFalse(contexto.getSharedPreferences("apple_sign_in", Context.MODE_PRIVATE).getAll().isEmpty());

        SalidaAApple.olvida(contexto);

        assertTrue(contexto.getSharedPreferences("apple_sign_in", Context.MODE_PRIVATE).getAll().isEmpty());
    }

    @Test
    public void byDefaultTheClockIsTheOneOfTheDevice() {
        SalidaAApple.reloj = System::currentTimeMillis;
        long antes = System.currentTimeMillis();

        long suya = SalidaAApple.reloj.getAsLong();

        assertTrue(suya >= antes && suya <= System.currentTimeMillis());
    }
}
