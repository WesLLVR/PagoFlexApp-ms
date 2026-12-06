package cl.duocuc.reportes.service;

import cl.duocuc.reportes.client.UsuarioClient;
import cl.duocuc.reportes.dto.AdjuntoResponse;
import cl.duocuc.reportes.dto.ArchivoAdjunto;
import cl.duocuc.reportes.dto.MensajeResponse;
import cl.duocuc.reportes.dto.RespuestaNuevaResponse;
import cl.duocuc.reportes.dto.UsuarioDto;
import cl.duocuc.reportes.model.Adjunto;
import cl.duocuc.reportes.model.EstadoReporte;
import cl.duocuc.reportes.model.HistorialEstado;
import cl.duocuc.reportes.model.Mensaje;
import cl.duocuc.reportes.model.Reporte;
import cl.duocuc.reportes.repository.AdjuntoRepository;
import cl.duocuc.reportes.repository.HistorialEstadoRepository;
import cl.duocuc.reportes.repository.MensajeRepository;
import cl.duocuc.reportes.repository.ReporteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MensajeService {

    private static final int LARGO_MAXIMO = 1000;
    private static final int MAXIMO_ADJUNTOS = 3;
    private static final int LARGO_NOMBRE = 150;

    private final ReporteRepository reporteRepository;
    private final HistorialEstadoRepository historialRepository;
    private final MensajeRepository mensajeRepository;
    private final AdjuntoRepository adjuntoRepository;
    private final UsuarioClient usuarioClient;
    private final AlmacenamientoService almacenamientoService;

    public List<MensajeResponse> listar(Long reporteId) {
        buscar(reporteId);
        List<Mensaje> mensajes = mensajeRepository.findByReporteIdOrderByIdAsc(reporteId);
        if (mensajes.isEmpty()) {
            return List.of();
        }
        Map<Long, List<Adjunto>> adjuntos = adjuntoRepository
                .findByMensajeIdIn(mensajes.stream().map(Mensaje::getId).toList()).stream()
                .collect(Collectors.groupingBy(Adjunto::getMensajeId));
        return mensajes.stream()
                .map(m -> aRespuesta(m, adjuntos.getOrDefault(m.getId(), List.of())))
                .toList();
    }

    public MensajeResponse enviar(Long reporteId, Long autorId, String texto, List<MultipartFile> archivos) {
        Reporte reporte = buscar(reporteId);
        if (reporte.getEstado() == EstadoReporte.CERRADO) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El reporte está cerrado y ya no recibe mensajes");
        }
        String contenido = texto == null ? "" : texto.trim();
        List<MultipartFile> validos = archivos == null ? List.of()
                : archivos.stream().filter(a -> a != null && !a.isEmpty()).toList();
        if (contenido.isEmpty() && validos.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Escribe un mensaje o adjunta un archivo");
        }
        if (contenido.length() > LARGO_MAXIMO) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El mensaje puede tener hasta 1000 caracteres");
        }
        if (validos.size() > MAXIMO_ADJUNTOS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Puedes adjuntar hasta 3 archivos por mensaje");
        }
        List<String> tipos = validos.stream().map(almacenamientoService::tipoDeAdjunto).toList();

        boolean deSoporte = !reporte.getUsuarioId().equals(autorId);
        String autor = deSoporte ? validarAgente(reporte, autorId) : reporte.getNombreUsuario();

        List<String> guardados = new ArrayList<>();
        try {
            for (int i = 0; i < validos.size(); i++) {
                guardados.add(almacenamientoService.guardarAdjunto(validos.get(i), tipos.get(i)));
            }
        } catch (ResponseStatusException e) {
            guardados.forEach(almacenamientoService::eliminar);
            throw e;
        }

        LocalDateTime ahora = LocalDateTime.now().withNano(0);
        Mensaje mensaje = mensajeRepository.save(Mensaje.builder()
                .reporteId(reporteId)
                .autorId(autorId)
                .autor(autor)
                .deSoporte(deSoporte)
                .texto(contenido.isEmpty() ? null : contenido)
                .fecha(ahora)
                .build());

        List<Adjunto> adjuntos = new ArrayList<>();
        for (int i = 0; i < validos.size(); i++) {
            adjuntos.add(adjuntoRepository.save(Adjunto.builder()
                    .mensajeId(mensaje.getId())
                    .nombre(nombreSeguro(validos.get(i).getOriginalFilename()))
                    .archivo(guardados.get(i))
                    .tipo(tipos.get(i))
                    .tamano(validos.get(i).getSize())
                    .build()));
        }

        actualizarEstado(reporte, deSoporte, autor, ahora);
        return aRespuesta(mensaje, adjuntos);
    }

    public ArchivoAdjunto adjunto(Long reporteId, Long adjuntoId) {
        Adjunto adjunto = adjuntoRepository.findById(adjuntoId)
                .filter(a -> mensajeRepository.findById(a.getMensajeId())
                        .map(m -> m.getReporteId().equals(reporteId))
                        .orElse(false))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Archivo no encontrado"));
        return new ArchivoAdjunto(adjunto.getNombre(), adjunto.getTipo(), almacenamientoService.leer(adjunto.getArchivo()));
    }

    public List<RespuestaNuevaResponse> respuestasNuevas(Long usuarioId, Long despuesDe) {
        List<Mensaje> mensajes = mensajeRepository.respuestasDeSoporte(usuarioId, despuesDe == null ? 0L : despuesDe);
        Map<Long, String> numeros = reporteRepository
                .findAllById(mensajes.stream().map(Mensaje::getReporteId).distinct().toList()).stream()
                .collect(Collectors.toMap(Reporte::getId, Reporte::getNumero));
        return mensajes.stream()
                .map(m -> new RespuestaNuevaResponse(m.getId(), m.getReporteId(), numeros.get(m.getReporteId()),
                        m.getAutor(), Objects.requireNonNullElse(m.getTexto(), ""), m.getFecha()))
                .toList();
    }

    private String validarAgente(Reporte reporte, Long autorId) {
        UsuarioDto agente = autorId == null ? null : usuarioClient.obtener(autorId);
        if (agente == null || !"AGENTE".equals(agente.rol())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No puedes escribir en este reporte");
        }
        if (reporte.getAgenteId() == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Primero toma el reporte para responder");
        }
        if (!reporte.getAgenteId().equals(agente.id())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Este reporte lo está gestionando otro agente");
        }
        if (reporte.getEstado() == EstadoReporte.RESUELTO) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El reporte ya está resuelto; el usuario puede reabrirlo respondiendo");
        }
        return agente.nombre();
    }

    private void actualizarEstado(Reporte reporte, boolean deSoporte, String autor, LocalDateTime fecha) {
        EstadoReporte anterior = reporte.getEstado();
        EstadoReporte nuevo = anterior;
        if (deSoporte && anterior == EstadoReporte.EN_GESTION) {
            nuevo = EstadoReporte.ESPERANDO_USUARIO;
        } else if (!deSoporte && (anterior == EstadoReporte.ESPERANDO_USUARIO || anterior == EstadoReporte.RESUELTO)) {
            nuevo = EstadoReporte.EN_GESTION;
            reporte.setFechaResolucion(null);
        }
        if (nuevo == anterior) {
            return;
        }
        reporte.setEstado(nuevo);
        reporteRepository.save(reporte);
        historialRepository.save(HistorialEstado.builder()
                .reporteId(reporte.getId())
                .estadoAnterior(anterior)
                .estadoNuevo(nuevo)
                .fecha(fecha)
                .autor(autor)
                .build());
    }

    private Reporte buscar(Long id) {
        return reporteRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reporte no encontrado"));
    }

    private String nombreSeguro(String original) {
        String nombre = original == null ? "" : original.replace('\\', '/');
        nombre = nombre.substring(nombre.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}\"]", "").trim();
        if (nombre.isEmpty()) {
            nombre = "adjunto";
        }
        return nombre.length() > LARGO_NOMBRE ? nombre.substring(nombre.length() - LARGO_NOMBRE) : nombre;
    }

    private MensajeResponse aRespuesta(Mensaje mensaje, List<Adjunto> adjuntos) {
        return new MensajeResponse(mensaje.getId(), mensaje.getAutorId(), mensaje.getAutor(), mensaje.isDeSoporte(),
                mensaje.getTexto(), mensaje.getFecha(),
                adjuntos.stream().map(a -> aRespuesta(mensaje.getReporteId(), a)).toList());
    }

    private AdjuntoResponse aRespuesta(Long reporteId, Adjunto adjunto) {
        String url = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/reportes/" + reporteId + "/adjuntos/" + adjunto.getId())
                .toUriString();
        return new AdjuntoResponse(adjunto.getId(), adjunto.getNombre(), adjunto.getTipo(), adjunto.getTamano(),
                adjunto.getTipo().startsWith("image/"), url);
    }
}
