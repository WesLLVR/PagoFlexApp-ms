package cl.duocuc.reportes;

import cl.duocuc.reportes.service.AlmacenamientoService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AlmacenamientoServiceTest {

    @TempDir
    Path carpeta;

    @Test
    void guardar_creaElArchivoYSePuedeLeerYEliminar() throws Exception {
        AlmacenamientoService almacenamiento = new AlmacenamientoService(carpeta.toString());

        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 13, 10};
        String nombre = almacenamiento.guardar(new MockMultipartFile("archivo", "foto.png", "image/png", png));

        assertTrue(nombre.endsWith(".png"));
        assertArrayEquals(png, almacenamiento.leer(nombre));
        almacenamiento.eliminar(nombre);
        assertFalse(Files.exists(carpeta.resolve(nombre)));
    }

    @Test
    void guardar_rechazaArchivosVaciosOQueNoSonImagen() {
        AlmacenamientoService almacenamiento = new AlmacenamientoService(carpeta.toString());

        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class, () -> almacenamiento.guardar(
                new MockMultipartFile("archivo", "vacio.jpg", "image/jpeg", new byte[0]))).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class, () -> almacenamiento.guardar(
                new MockMultipartFile("archivo", "datos.txt", "text/plain", new byte[]{1}))).getStatusCode());
        assertEquals("La imagen debe ser JPG, PNG o WEBP", assertThrows(ResponseStatusException.class, () -> almacenamiento.guardar(
                new MockMultipartFile("archivo", "falsa.jpg", "image/jpeg", "no es imagen".getBytes()))).getReason());
        assertEquals("La imagen puede pesar hasta 5 MB", assertThrows(ResponseStatusException.class, () -> almacenamiento.guardar(
                new MockMultipartFile("archivo", "grande.jpg", "image/jpeg", new byte[5 * 1024 * 1024 + 1]))).getReason());
    }

    @Test
    void guardar_aceptaJpgYWebpConSuExtension() {
        AlmacenamientoService almacenamiento = new AlmacenamientoService(carpeta.toString());

        assertTrue(almacenamiento.guardar(new MockMultipartFile("archivo", "a.jpg", "image/jpeg",
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1})).endsWith(".jpg"));
        assertTrue(almacenamiento.guardar(new MockMultipartFile("archivo", "a.webp", "image/webp",
                "RIFF0000WEBPVP8 ".getBytes())).endsWith(".webp"));
    }

    @Test
    void leer_archivoInexistente_responde404YEliminarNullNoFalla() {
        AlmacenamientoService almacenamiento = new AlmacenamientoService(carpeta.resolve("nueva").toString());

        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> almacenamiento.leer("no-existe.jpg")).getStatusCode());
        assertDoesNotThrow(() -> almacenamiento.eliminar(null));
    }

    @Test
    void adjunto_reconoceElTipoPorElContenidoYLoGuarda() {
        AlmacenamientoService almacenamiento = new AlmacenamientoService(carpeta.toString());
        byte[] pdf = "%PDF-1.7 documento".getBytes();
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 1};
        byte[] jpg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1};
        byte[] webp = "RIFF0000WEBPVP8".getBytes();
        MockMultipartFile documento = new MockMultipartFile("archivos", "c.pdf", "image/png", pdf);

        assertEquals("application/pdf", almacenamiento.tipoDeAdjunto(documento));
        assertEquals("image/png", almacenamiento.tipoDeAdjunto(new MockMultipartFile("archivos", "a.png", "image/png", png)));
        assertEquals("image/jpeg", almacenamiento.tipoDeAdjunto(new MockMultipartFile("archivos", "a.jpg", "image/jpeg", jpg)));
        assertEquals("image/webp", almacenamiento.tipoDeAdjunto(new MockMultipartFile("archivos", "a.webp", "image/webp", webp)));

        String nombre = almacenamiento.guardarAdjunto(documento, "application/pdf");

        assertTrue(nombre.endsWith(".pdf"));
        assertArrayEquals(pdf, almacenamiento.leer(nombre));
    }

    @Test
    void adjunto_vacioGrandeODeOtroTipo_responde400() {
        AlmacenamientoService almacenamiento = new AlmacenamientoService(carpeta.toString());
        byte[] grande = new byte[5 * 1024 * 1024 + 1];
        grande[0] = '%';

        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class, () -> almacenamiento.tipoDeAdjunto(
                new MockMultipartFile("archivos", "v.pdf", "application/pdf", new byte[0]))).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class, () -> almacenamiento.tipoDeAdjunto(
                null)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class, () -> almacenamiento.tipoDeAdjunto(
                new MockMultipartFile("archivos", "g.pdf", "application/pdf", grande))).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class, () -> almacenamiento.tipoDeAdjunto(
                new MockMultipartFile("archivos", "falso.pdf", "application/pdf", "<script>".getBytes()))).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class, () -> almacenamiento.tipoDeAdjunto(
                new MockMultipartFile("archivos", "x", "image/webp", "RIFF0000AVI ".getBytes()))).getStatusCode());
    }
}
