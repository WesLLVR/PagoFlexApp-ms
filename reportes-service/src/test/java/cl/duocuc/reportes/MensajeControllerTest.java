package cl.duocuc.reportes;

import cl.duocuc.reportes.controller.MensajeController;
import cl.duocuc.reportes.dto.AdjuntoResponse;
import cl.duocuc.reportes.dto.ArchivoAdjunto;
import cl.duocuc.reportes.dto.MensajeResponse;
import cl.duocuc.reportes.dto.RespuestaNuevaResponse;
import cl.duocuc.reportes.service.MensajeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class MensajeControllerTest {

    @Mock
    private MensajeService mensajeService;

    @InjectMocks
    private MensajeController mensajeController;

    private MockMvc mockMvc;

    @BeforeEach
    void preparar() {
        mockMvc = MockMvcBuilders.standaloneSetup(mensajeController).build();
    }

    private MensajeResponse mensaje() {
        return new MensajeResponse(50L, 4L, "Matías Soto", false, "Adjunto el comprobante", LocalDateTime.now(),
                List.of(new AdjuntoResponse(7L, "comprobante.pdf", "application/pdf", 8, false,
                        "http://localhost/api/reportes/11/adjuntos/7")));
    }

    @Test
    void listar_devuelveLaConversacion() throws Exception {
        when(mensajeService.listar(11L)).thenReturn(List.of(mensaje()));

        mockMvc.perform(get("/api/reportes/11/mensajes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].texto").value("Adjunto el comprobante"))
                .andExpect(jsonPath("$[0].adjuntos[0].nombre").value("comprobante.pdf"));
    }

    @Test
    void enviar_recibeTextoYArchivos() throws Exception {
        when(mensajeService.enviar(eq(11L), eq(4L), eq("Adjunto el comprobante"), anyList())).thenReturn(mensaje());

        mockMvc.perform(multipart("/api/reportes/11/mensajes")
                        .file(new MockMultipartFile("archivos", "comprobante.pdf", "application/pdf", "%PDF-1".getBytes()))
                        .param("autorId", "4")
                        .param("texto", "Adjunto el comprobante"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(50));
    }

    @Test
    void adjunto_seMuestraEnLineaConSuTipo() throws Exception {
        when(mensajeService.adjunto(11L, 7L))
                .thenReturn(new ArchivoAdjunto("comprobante.pdf", "application/pdf", new byte[]{1, 2}));

        mockMvc.perform(get("/api/reportes/11/adjuntos/7"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(new byte[]{1, 2}));
    }

    @Test
    void respuestasNuevas_usaElCursorRecibido() throws Exception {
        when(mensajeService.respuestasNuevas(4L, 40L)).thenReturn(List.of(
                new RespuestaNuevaResponse(41L, 11L, "REP-0011", "Daniela Ortiz", "¿Me envías el comprobante?",
                        LocalDateTime.now())));

        mockMvc.perform(get("/api/reportes/respuestas").param("usuarioId", "4").param("despuesDe", "40"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].numero").value("REP-0011"));
    }
}
