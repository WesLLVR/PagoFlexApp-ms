package cl.duocuc.compromisos.dto;

import java.time.LocalDate;

public record RegistroCompromisoRequest(
        Long empresaId,
        Long ejecutivoId,
        String rut,
        String nombre,
        String correo,
        String telefono,
        String concepto,
        String tipoMonto,
        Integer totalCuotas,
        Integer monto,
        LocalDate vencimiento
) {
}
