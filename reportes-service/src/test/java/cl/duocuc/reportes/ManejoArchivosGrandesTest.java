package cl.duocuc.reportes;

import cl.duocuc.reportes.config.ManejoArchivosGrandes;
import org.junit.jupiter.api.Test;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ManejoArchivosGrandesTest {

    @Test
    void archivoSobreElLimite_responde400ConMensajeClaro() {
        var respuesta = new ManejoArchivosGrandes().archivoMuyGrande(new MaxUploadSizeExceededException(5L * 1024 * 1024));

        assertEquals(400, respuesta.getStatusCode().value());
        assertEquals("Cada archivo puede pesar hasta 5 MB", respuesta.getBody().get("message"));
    }
}
