package cl.duocuc.reportes.dto;

import java.time.LocalDateTime;

public record RespuestaNuevaResponse(Long mensajeId, Long reporteId, String numero, String autor, String texto,
                                     LocalDateTime fecha) {
}
