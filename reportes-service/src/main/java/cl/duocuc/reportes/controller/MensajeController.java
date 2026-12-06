package cl.duocuc.reportes.controller;

import cl.duocuc.reportes.dto.ArchivoAdjunto;
import cl.duocuc.reportes.dto.MensajeResponse;
import cl.duocuc.reportes.dto.RespuestaNuevaResponse;
import cl.duocuc.reportes.service.MensajeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@Tag(name = "Mensajes", description = "Conversación entre el usuario y soporte dentro de un reporte")
@RestController
@RequestMapping("/api/reportes")
@RequiredArgsConstructor
public class MensajeController {

    private final MensajeService mensajeService;

    @Operation(summary = "Mensajes de un reporte en orden de envío")
    @GetMapping("/{id}/mensajes")
    public List<MensajeResponse> listar(@PathVariable Long id) {
        return mensajeService.listar(id);
    }

    @Operation(summary = "Envía un mensaje con hasta 3 imágenes o PDF adjuntos")
    @PostMapping(value = "/{id}/mensajes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public MensajeResponse enviar(
            @PathVariable Long id,
            @RequestParam Long autorId,
            @RequestParam(required = false) String texto,
            @RequestParam(required = false) List<MultipartFile> archivos) {
        return mensajeService.enviar(id, autorId, texto, archivos);
    }

    @Operation(summary = "Descarga un archivo adjunto")
    @GetMapping("/{id}/adjuntos/{adjuntoId}")
    public ResponseEntity<byte[]> adjunto(@PathVariable Long id, @PathVariable Long adjuntoId) {
        ArchivoAdjunto archivo = mensajeService.adjunto(id, adjuntoId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(archivo.tipo()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(archivo.nombre(), StandardCharsets.UTF_8)
                        .build()
                        .toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(archivo.contenido());
    }

    @Operation(summary = "Respuestas de soporte posteriores a un mensaje, para avisar al usuario")
    @GetMapping("/respuestas")
    public List<RespuestaNuevaResponse> respuestasNuevas(
            @RequestParam Long usuarioId,
            @RequestParam(defaultValue = "0") Long despuesDe) {
        return mensajeService.respuestasNuevas(usuarioId, despuesDe);
    }
}
