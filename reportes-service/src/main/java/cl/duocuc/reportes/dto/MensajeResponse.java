package cl.duocuc.reportes.dto;

import java.time.LocalDateTime;
import java.util.List;

public record MensajeResponse(Long id, Long autorId, String autor, boolean deSoporte, String texto,
                              LocalDateTime fecha, List<AdjuntoResponse> adjuntos) {
}
