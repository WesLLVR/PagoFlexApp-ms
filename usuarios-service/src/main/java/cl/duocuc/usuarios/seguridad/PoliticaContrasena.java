package cl.duocuc.usuarios.seguridad;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class PoliticaContrasena {

    private static final String MAYUSCULAS = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String MINUSCULAS = "abcdefghijkmnopqrstuvwxyz";
    private static final String NUMEROS = "23456789";
    private static final String ESPECIALES = "#$%&*+?!@";
    private static final int LARGO_TEMPORAL = 12;

    private PoliticaContrasena() {
    }

    public static List<String> incumplidas(String contrasena) {
        String valor = contrasena == null ? "" : contrasena;
        return Arrays.stream(ReglaContrasena.values())
                .filter(regla -> !regla.cumple(valor))
                .map(ReglaContrasena::getDescripcion)
                .toList();
    }

    public static void validar(String contrasena) {
        List<String> errores = incumplidas(contrasena);
        if (!errores.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La contraseña no es segura: " + errores.getFirst());
        }
    }

    public static String generarTemporal(SecureRandom aleatorio) {
        List<Character> caracteres = new ArrayList<>();
        caracteres.add(elegir(MAYUSCULAS, aleatorio));
        caracteres.add(elegir(MINUSCULAS, aleatorio));
        caracteres.add(elegir(NUMEROS, aleatorio));
        caracteres.add(elegir(ESPECIALES, aleatorio));
        String todos = MAYUSCULAS + MINUSCULAS + NUMEROS + ESPECIALES;
        while (caracteres.size() < LARGO_TEMPORAL) {
            caracteres.add(elegir(todos, aleatorio));
        }
        Collections.shuffle(caracteres, aleatorio);
        StringBuilder clave = new StringBuilder();
        caracteres.forEach(clave::append);
        return clave.toString();
    }

    private static char elegir(String opciones, SecureRandom aleatorio) {
        return opciones.charAt(aleatorio.nextInt(opciones.length()));
    }
}
