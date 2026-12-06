package cl.duocuc.usuarios;

import cl.duocuc.usuarios.service.AlmacenamientoService;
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
}
