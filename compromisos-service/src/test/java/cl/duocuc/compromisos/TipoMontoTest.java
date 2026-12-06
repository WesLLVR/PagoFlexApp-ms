package cl.duocuc.compromisos;

import cl.duocuc.compromisos.model.TipoMonto;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class TipoMontoTest {

    @Test
    void total_seRepartePartesIgualesYLaUltimaAjusta() {
        assertArrayEquals(new int[]{100_000, 100_000, 100_000}, TipoMonto.TOTAL.repartir(300_000, 3));
        assertArrayEquals(new int[]{33_333, 33_333, 33_334}, TipoMonto.TOTAL.repartir(100_000, 3));
        assertEquals(1_000_001, Arrays.stream(TipoMonto.TOTAL.repartir(1_000_001, 7)).sum());
    }

    @Test
    void porCuota_repiteElMismoValor() {
        assertArrayEquals(new int[]{15_000, 15_000}, TipoMonto.POR_CUOTA.repartir(15_000, 2));
        assertArrayEquals(new int[]{25_000}, TipoMonto.POR_CUOTA.repartir(25_000, 1));
    }
}
