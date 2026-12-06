package cl.duocuc.usuarios.service;

import cl.duocuc.usuarios.model.Usuario;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Slf4j
@Service
public class CorreoService {

    private final JavaMailSender enviador;
    private final String remitente;

    public CorreoService(JavaMailSender enviador, @Value("${spring.mail.username:}") String remitente) {
        this.enviador = enviador;
        this.remitente = remitente == null ? "" : remitente.trim();
    }

    public boolean configurado() {
        return !remitente.isEmpty();
    }

    public void enviarCodigoRecuperacion(Usuario usuario, String codigo, int minutosVigencia) {
        String texto = """
                Hola %s:

                Recibimos una solicitud para recuperar tu contraseña de PagoFlex.
                Tu código de verificación es: %s

                El código vence en %d minutos y solo se puede usar una vez.
                Si no fuiste tú, ignora este correo: tu contraseña no cambiará.

                Equipo PagoFlex""".formatted(primerNombre(usuario), codigo, minutosVigencia);
        enviar(usuario.getCorreo(), "PagoFlex: tu código de recuperación", texto);
    }

    public void enviarClaveTemporal(Usuario usuario, String clave) {
        String texto = """
                Hola %s:

                Se creó tu cuenta en PagoFlex con el rol %s.

                Correo de acceso: %s
                Contraseña temporal: %s

                Por seguridad, la primera vez que inicies sesión la app te pedirá crear una contraseña nueva.
                No compartas esta contraseña con nadie.

                Equipo PagoFlex""".formatted(primerNombre(usuario), usuario.getRol().getEtiqueta(),
                usuario.getCorreo(), clave);
        enviar(usuario.getCorreo(), "PagoFlex: tu cuenta y contraseña temporal", texto);
    }

    private void enviar(String destino, String asunto, String texto) {
        if (!configurado()) {
            log.warn("""

                    ===== Correo no configurado: se muestra aquí en lugar de enviarse =====
                    Para: {}
                    Asunto: {}

                    {}
                    =======================================================================""", destino, asunto, texto);
            return;
        }
        SimpleMailMessage mensaje = new SimpleMailMessage();
        mensaje.setFrom("PagoFlex <" + remitente + ">");
        mensaje.setTo(destino);
        mensaje.setSubject(asunto);
        mensaje.setText(texto);
        try {
            enviador.send(mensaje);
        } catch (MailException e) {
            log.error("No se pudo enviar el correo a {}: {}", destino, e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "No pudimos enviar el correo. Revisa tu conexión e inténtalo de nuevo");
        }
    }

    private String primerNombre(Usuario usuario) {
        return usuario.getNombre().split(" ")[0];
    }
}
