package cl.duocuc.reportes;

import cl.duocuc.reportes.client.UsuarioClient;
import cl.duocuc.reportes.dto.ArchivoAdjunto;
import cl.duocuc.reportes.dto.MensajeResponse;
import cl.duocuc.reportes.dto.RespuestaNuevaResponse;
import cl.duocuc.reportes.dto.UsuarioDto;
import cl.duocuc.reportes.model.Adjunto;
import cl.duocuc.reportes.model.EstadoReporte;
import cl.duocuc.reportes.model.HistorialEstado;
import cl.duocuc.reportes.model.Mensaje;
import cl.duocuc.reportes.model.MotivoReporte;
import cl.duocuc.reportes.model.Reporte;
import cl.duocuc.reportes.repository.AdjuntoRepository;
import cl.duocuc.reportes.repository.HistorialEstadoRepository;
import cl.duocuc.reportes.repository.MensajeRepository;
import cl.duocuc.reportes.repository.ReporteRepository;
import cl.duocuc.reportes.service.AlmacenamientoService;
import cl.duocuc.reportes.service.MensajeService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MensajeServiceTest {

    @Mock
    private ReporteRepository reporteRepository;

    @Mock
    private HistorialEstadoRepository historialRepository;

    @Mock
    private MensajeRepository mensajeRepository;

    @Mock
    private AdjuntoRepository adjuntoRepository;

    @Mock
    private UsuarioClient usuarioClient;

    @Mock
    private AlmacenamientoService almacenamientoService;

    @InjectMocks
    private MensajeService mensajeService;

    @BeforeEach
    void prepararPeticion() {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
    }

    @AfterEach
    void limpiarPeticion() {
        RequestContextHolder.resetRequestAttributes();
    }

    private Reporte reporte(EstadoReporte estado, Long agenteId) {
        return Reporte.builder()
                .id(11L).numero("REP-0011").compromisoId(48L).folio("CP-2026-0109").concepto("Arancel")
                .empresa("Instituto Cordillera").usuarioId(4L).nombreUsuario("Matías Soto")
                .motivo(MotivoReporte.YA_PAGUE).comentario("Pagué por transferencia").estado(estado)
                .agenteId(agenteId).nombreAgente(agenteId == null ? null : "Daniela Ortiz")
                .fechaCreacion(LocalDateTime.now())
                .build();
    }

    private void conReporte(Reporte reporte) {
        when(reporteRepository.findById(11L)).thenReturn(Optional.of(reporte));
    }

    private void guardarMensajeConId() {
        when(mensajeRepository.save(any(Mensaje.class))).thenAnswer(invocacion -> {
            Mensaje mensaje = invocacion.getArgument(0);
            mensaje.setId(50L);
            return mensaje;
        });
    }

    private void agenteDaniela() {
        when(usuarioClient.obtener(10L)).thenReturn(new UsuarioDto(10L, "Daniela Ortiz", "AGENTE"));
    }

    private MockMultipartFile archivo(String nombre) {
        return new MockMultipartFile("archivos", nombre, "application/pdf", "%PDF-1.4".getBytes());
    }

    @Test
    void enviar_usuarioConReporteAbierto_guardaElMensajeSinCambiarEstado() {
        Reporte reporte = reporte(EstadoReporte.ABIERTO, null);
        conReporte(reporte);
        guardarMensajeConId();

        MensajeResponse respuesta = mensajeService.enviar(11L, 4L, "  Adjunto más información  ", null);

        assertEquals("Adjunto más información", respuesta.texto());
        assertEquals("Matías Soto", respuesta.autor());
        assertFalse(respuesta.deSoporte());
        assertEquals(EstadoReporte.ABIERTO, reporte.getEstado());
        verify(historialRepository, never()).save(any(HistorialEstado.class));
    }

    @Test
    void enviar_soporteEnGestion_quedaEsperandoRespuestaDelUsuario() {
        Reporte reporte = reporte(EstadoReporte.EN_GESTION, 10L);
        conReporte(reporte);
        agenteDaniela();
        guardarMensajeConId();

        MensajeResponse respuesta = mensajeService.enviar(11L, 10L, "¿Me envías el comprobante?", List.of());

        assertTrue(respuesta.deSoporte());
        assertEquals(EstadoReporte.ESPERANDO_USUARIO, reporte.getEstado());
        verify(historialRepository).save(any(HistorialEstado.class));
    }

    @Test
    void enviar_usuarioRespondeConAdjunto_vuelveAEnGestion() {
        Reporte reporte = reporte(EstadoReporte.ESPERANDO_USUARIO, 10L);
        conReporte(reporte);
        guardarMensajeConId();
        MockMultipartFile pdf = archivo("C:\\Documentos\\comprobante.pdf");
        when(almacenamientoService.tipoDeAdjunto(pdf)).thenReturn("application/pdf");
        when(almacenamientoService.guardarAdjunto(pdf, "application/pdf")).thenReturn("abc.pdf");
        when(adjuntoRepository.save(any(Adjunto.class))).thenAnswer(invocacion -> {
            Adjunto adjunto = invocacion.getArgument(0);
            adjunto.setId(7L);
            return adjunto;
        });

        MensajeResponse respuesta = mensajeService.enviar(11L, 4L, "", List.of(pdf));

        assertNull(respuesta.texto());
        assertEquals(1, respuesta.adjuntos().size());
        assertEquals("comprobante.pdf", respuesta.adjuntos().get(0).nombre());
        assertFalse(respuesta.adjuntos().get(0).imagen());
        assertTrue(respuesta.adjuntos().get(0).url().endsWith("/api/reportes/11/adjuntos/7"));
        assertEquals(EstadoReporte.EN_GESTION, reporte.getEstado());
    }

    @Test
    void enviar_usuarioEnReporteResuelto_loReabre() {
        Reporte reporte = reporte(EstadoReporte.RESUELTO, 10L);
        reporte.setFechaResolucion(LocalDateTime.now());
        conReporte(reporte);
        guardarMensajeConId();

        mensajeService.enviar(11L, 4L, "Sigue apareciendo como pendiente", null);

        assertEquals(EstadoReporte.EN_GESTION, reporte.getEstado());
        assertNull(reporte.getFechaResolucion());
    }

    @Test
    void enviar_soporteEsperandoRespuesta_noRegistraOtroCambio() {
        Reporte reporte = reporte(EstadoReporte.ESPERANDO_USUARIO, 10L);
        conReporte(reporte);
        agenteDaniela();
        guardarMensajeConId();

        mensajeService.enviar(11L, 10L, "Quedo atenta", null);

        assertEquals(EstadoReporte.ESPERANDO_USUARIO, reporte.getEstado());
        verify(reporteRepository, never()).save(any(Reporte.class));
    }

    @Test
    void enviar_reporteCerrado_responde409() {
        conReporte(reporte(EstadoReporte.CERRADO, 10L));

        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> mensajeService.enviar(11L, 4L, "Hola", null)).getStatusCode());
    }

    @Test
    void enviar_sinTextoNiArchivos_oMuyLargo_oDemasiadosArchivos_responde400() {
        conReporte(reporte(EstadoReporte.EN_GESTION, 10L));
        List<MultipartFile> cuatro = List.of(archivo("1.pdf"), archivo("2.pdf"), archivo("3.pdf"), archivo("4.pdf"));

        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> mensajeService.enviar(11L, 4L, "   ", List.of(new MockMultipartFile("archivos", new byte[0]))))
                .getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> mensajeService.enviar(11L, 4L, "a".repeat(1001), null)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> mensajeService.enviar(11L, 4L, "Comprobantes", cuatro)).getStatusCode());
        verify(mensajeRepository, never()).save(any(Mensaje.class));
    }

    @Test
    void enviar_personaQueNoEsElDuenoNiAgente_responde403() {
        conReporte(reporte(EstadoReporte.EN_GESTION, 10L));
        when(usuarioClient.obtener(1L)).thenReturn(new UsuarioDto(1L, "Camila Rojas", "USUARIO_FINAL"));

        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                () -> mensajeService.enviar(11L, 1L, "Hola", null)).getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                () -> mensajeService.enviar(11L, null, "Hola", null)).getStatusCode());
    }

    @Test
    void enviar_agenteSinTomarlo_oDeOtroAgente_oResuelto_falla() {
        agenteDaniela();

        conReporte(reporte(EstadoReporte.ABIERTO, null));
        ResponseStatusException sinTomar = assertThrows(ResponseStatusException.class,
                () -> mensajeService.enviar(11L, 10L, "Hola", null));
        assertEquals("Primero toma el reporte para responder", sinTomar.getReason());

        conReporte(reporte(EstadoReporte.EN_GESTION, 9L));
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                () -> mensajeService.enviar(11L, 10L, "Hola", null)).getStatusCode());

        conReporte(reporte(EstadoReporte.RESUELTO, 10L));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> mensajeService.enviar(11L, 10L, "Hola", null)).getStatusCode());
    }

    @Test
    void enviar_siFallaGuardarUnArchivo_borraLosYaGuardados() {
        conReporte(reporte(EstadoReporte.EN_GESTION, 10L));
        MockMultipartFile primero = archivo("1.pdf");
        MockMultipartFile segundo = archivo("2.pdf");
        when(almacenamientoService.tipoDeAdjunto(any())).thenReturn("application/pdf");
        when(almacenamientoService.guardarAdjunto(primero, "application/pdf")).thenReturn("uno.pdf");
        when(almacenamientoService.guardarAdjunto(segundo, "application/pdf"))
                .thenThrow(new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Disco lleno"));

        assertThrows(ResponseStatusException.class,
                () -> mensajeService.enviar(11L, 4L, "Comprobantes", List.of(primero, segundo)));

        verify(almacenamientoService).eliminar("uno.pdf");
        verify(mensajeRepository, never()).save(any(Mensaje.class));
    }

    @Test
    void listar_devuelveLosMensajesConSusAdjuntos() {
        conReporte(reporte(EstadoReporte.EN_GESTION, 10L));
        Mensaje pregunta = Mensaje.builder().id(1L).reporteId(11L).autorId(10L).autor("Daniela Ortiz")
                .deSoporte(true).texto("¿Tienes el comprobante?").fecha(LocalDateTime.now()).build();
        Mensaje respuesta = Mensaje.builder().id(2L).reporteId(11L).autorId(4L).autor("Matías Soto")
                .deSoporte(false).fecha(LocalDateTime.now()).build();
        when(mensajeRepository.findByReporteIdOrderByIdAsc(11L)).thenReturn(List.of(pregunta, respuesta));
        when(adjuntoRepository.findByMensajeIdIn(List.of(1L, 2L))).thenReturn(List.of(
                Adjunto.builder().id(5L).mensajeId(2L).nombre("foto.jpg").archivo("x.jpg").tipo("image/jpeg").tamano(10).build()));

        List<MensajeResponse> mensajes = mensajeService.listar(11L);

        assertEquals(2, mensajes.size());
        assertTrue(mensajes.get(0).adjuntos().isEmpty());
        assertTrue(mensajes.get(1).adjuntos().get(0).imagen());
    }

    @Test
    void listar_sinMensajes_devuelveListaVacia() {
        conReporte(reporte(EstadoReporte.ABIERTO, null));
        when(mensajeRepository.findByReporteIdOrderByIdAsc(11L)).thenReturn(List.of());

        assertTrue(mensajeService.listar(11L).isEmpty());
        verify(adjuntoRepository, never()).findByMensajeIdIn(any());
    }

    @Test
    void listar_reporteInexistente_responde404() {
        when(reporteRepository.findById(99L)).thenReturn(Optional.empty());

        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> mensajeService.listar(99L)).getStatusCode());
    }

    @Test
    void adjunto_delMismoReporte_devuelveElArchivo() {
        when(adjuntoRepository.findById(5L)).thenReturn(Optional.of(
                Adjunto.builder().id(5L).mensajeId(2L).nombre("foto.jpg").archivo("x.jpg").tipo("image/jpeg").build()));
        when(mensajeRepository.findById(2L)).thenReturn(Optional.of(Mensaje.builder().id(2L).reporteId(11L).build()));
        when(almacenamientoService.leer("x.jpg")).thenReturn(new byte[]{1, 2});

        ArchivoAdjunto archivo = mensajeService.adjunto(11L, 5L);

        assertEquals("foto.jpg", archivo.nombre());
        assertArrayEquals(new byte[]{1, 2}, archivo.contenido());
    }

    @Test
    void adjunto_deOtroReporte_responde404() {
        when(adjuntoRepository.findById(5L)).thenReturn(Optional.of(
                Adjunto.builder().id(5L).mensajeId(2L).nombre("foto.jpg").archivo("x.jpg").tipo("image/jpeg").build()));
        when(mensajeRepository.findById(2L)).thenReturn(Optional.of(Mensaje.builder().id(2L).reporteId(12L).build()));

        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> mensajeService.adjunto(11L, 5L)).getStatusCode());
        verify(almacenamientoService, never()).leer(anyString());
    }

    @Test
    void respuestasNuevas_incluyeElNumeroDelReporte() {
        when(mensajeRepository.respuestasDeSoporte(4L, 40L)).thenReturn(List.of(
                Mensaje.builder().id(41L).reporteId(11L).autor("Daniela Ortiz").deSoporte(true).fecha(LocalDateTime.now()).build()));
        when(reporteRepository.findAllById(List.of(11L))).thenReturn(List.of(reporte(EstadoReporte.ESPERANDO_USUARIO, 10L)));

        List<RespuestaNuevaResponse> respuestas = mensajeService.respuestasNuevas(4L, 40L);

        assertEquals("REP-0011", respuestas.get(0).numero());
        assertEquals("", respuestas.get(0).texto());
        verify(mensajeRepository).respuestasDeSoporte(eq(4L), eq(40L));
    }

    @Test
    void respuestasNuevas_sinCursor_empiezaDesdeCero() {
        when(mensajeRepository.respuestasDeSoporte(4L, 0L)).thenReturn(List.of());
        when(reporteRepository.findAllById(List.of())).thenReturn(List.of());

        assertTrue(mensajeService.respuestasNuevas(4L, null).isEmpty());
    }

    @Test
    void enviar_nombreDeArchivoVacio_usaUnNombreGenerico() {
        conReporte(reporte(EstadoReporte.EN_GESTION, 10L));
        guardarMensajeConId();
        MockMultipartFile sinNombre = new MockMultipartFile("archivos", "", "application/pdf", "%PDF-1".getBytes());
        when(almacenamientoService.tipoDeAdjunto(sinNombre)).thenReturn("application/pdf");
        when(almacenamientoService.guardarAdjunto(sinNombre, "application/pdf")).thenReturn("y.pdf");
        when(adjuntoRepository.save(any(Adjunto.class))).thenAnswer(invocacion -> invocacion.getArgument(0));
        ArgumentCaptor<Adjunto> captor = ArgumentCaptor.forClass(Adjunto.class);

        mensajeService.enviar(11L, 4L, null, List.of(sinNombre));

        verify(adjuntoRepository).save(captor.capture());
        assertEquals("adjunto", captor.getValue().getNombre());
    }
}
