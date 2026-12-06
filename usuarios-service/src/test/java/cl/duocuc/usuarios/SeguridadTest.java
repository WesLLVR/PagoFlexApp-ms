package cl.duocuc.usuarios;

import cl.duocuc.usuarios.config.SeguridadConfig;
import cl.duocuc.usuarios.model.Rol;
import cl.duocuc.usuarios.model.Usuario;
import cl.duocuc.usuarios.seguridad.PoliticaContrasena;
import cl.duocuc.usuarios.seguridad.ReglaContrasena;
import cl.duocuc.usuarios.seguridad.Rut;
import cl.duocuc.usuarios.service.CorreoService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class SeguridadTest {

    @Test
    void reglas_cadaUnaDetectaLoQueFalta() {
        assertFalse(ReglaContrasena.LARGO.cumple("Ab1#"));
        assertFalse(ReglaContrasena.LARGO.cumple("Ab1#".repeat(17)));
        assertFalse(ReglaContrasena.MAYUSCULA.cumple("pagoflex#2026"));
        assertFalse(ReglaContrasena.MINUSCULA.cumple("PAGOFLEX#2026"));
        assertFalse(ReglaContrasena.NUMERO.cumple("PagoFlex#"));
        assertFalse(ReglaContrasena.ESPECIAL.cumple("PagoFlex2026"));
        assertFalse(ReglaContrasena.SIN_ESPACIOS.cumple("Pago Flex#2026"));
        assertEquals(6, ReglaContrasena.values().length);
    }

    @Test
    void politica_listaLasReglasIncumplidasYValida() {
        assertTrue(PoliticaContrasena.incumplidas("PagoFlex#2026").isEmpty());
        assertEquals(List.of(
                ReglaContrasena.LARGO.getDescripcion(),
                ReglaContrasena.MAYUSCULA.getDescripcion(),
                ReglaContrasena.NUMERO.getDescripcion(),
                ReglaContrasena.ESPECIAL.getDescripcion()), PoliticaContrasena.incumplidas("abc"));
        assertEquals(6, PoliticaContrasena.incumplidas(null).size() + 1);

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> PoliticaContrasena.validar("abc"));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertTrue(error.getReason().startsWith("La contraseña no es segura"));
        PoliticaContrasena.validar("PagoFlex#2026");
    }

    @Test
    void claveTemporal_siempreCumpleLaPoliticaYNoSeRepite() {
        SecureRandom aleatorio = new SecureRandom();
        Set<String> generadas = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            String clave = PoliticaContrasena.generarTemporal(aleatorio);
            assertEquals(12, clave.length());
            assertTrue(PoliticaContrasena.incumplidas(clave).isEmpty(), clave);
            generadas.add(clave);
        }
        assertEquals(200, generadas.size());
    }

    @Test
    void rut_validaElDigitoVerificador() {
        assertTrue(Rut.valido("15.834.207-3"));
        assertTrue(Rut.valido("158342073"));
        assertTrue(Rut.valido("6.893.541-5"));
        assertFalse(Rut.valido("15.834.207-4"));
        assertFalse(Rut.valido("ab.cde.fgh-1"));
        assertFalse(Rut.valido("1"));
        assertFalse(Rut.valido(null));
    }

    @Test
    void rut_seFormateaConPuntosYGuion() {
        assertEquals("15.834.207-3", Rut.formatear("158342073"));
        assertEquals("6.893.541-5", Rut.formatear("6893541-5"));
    }

    @Test
    void cifrador_guardaHashBcryptYNoElTextoPlano() {
        PasswordEncoder cifrador = new SeguridadConfig().passwordEncoder();
        String hash = cifrador.encode("PagoFlex#2026");

        assertTrue(hash.startsWith("$2"));
        assertEquals(60, hash.length());
        assertTrue(cifrador.matches("PagoFlex#2026", hash));
        assertFalse(cifrador.matches("pagoflex#2026", hash));
    }

    private Usuario camila() {
        return Usuario.builder().nombre("Camila Rojas").correo("camila@pagoflex.cl").rol(Rol.USUARIO_FINAL).build();
    }

    @Test
    void correo_sinConfigurar_noIntentaEnviar() {
        JavaMailSender enviador = mock(JavaMailSender.class);
        CorreoService correo = new CorreoService(enviador, " ");

        correo.enviarCodigoRecuperacion(camila(), "123456", 15);

        assertFalse(correo.configurado());
        verify(enviador, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void correo_configurado_enviaElCodigoYLaClaveTemporal() {
        JavaMailSender enviador = mock(JavaMailSender.class);
        CorreoService correo = new CorreoService(enviador, "pagoflex.app@gmail.com");
        ArgumentCaptor<SimpleMailMessage> mensaje = ArgumentCaptor.forClass(SimpleMailMessage.class);

        correo.enviarCodigoRecuperacion(camila(), "482913", 15);
        verify(enviador).send(mensaje.capture());
        assertEquals("camila@pagoflex.cl", mensaje.getValue().getTo()[0]);
        assertTrue(mensaje.getValue().getText().contains("482913"));
        assertTrue(mensaje.getValue().getText().startsWith("Hola Camila"));

        correo.enviarClaveTemporal(camila(), "Xy7#kLm2Pq9!");
        verify(enviador, org.mockito.Mockito.times(2)).send(mensaje.capture());
        assertTrue(mensaje.getValue().getText().contains("Xy7#kLm2Pq9!"));
        assertTrue(mensaje.getValue().getSubject().contains("contraseña temporal"));
    }

    @Test
    void correo_siGmailFalla_responde503() {
        JavaMailSender enviador = mock(JavaMailSender.class);
        doThrow(new MailSendException("sin conexión")).when(enviador).send(any(SimpleMailMessage.class));
        CorreoService correo = new CorreoService(enviador, "pagoflex.app@gmail.com");

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> correo.enviarClaveTemporal(camila(), "Xy7#kLm2Pq9!"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
    }
}
