package cl.duocuc.usuarios.seguridad;

import java.util.Locale;

public final class Rut {

    private Rut() {
    }

    public static boolean valido(String rut) {
        if (rut == null) {
            return false;
        }
        String limpio = rut.replace(".", "").replace("-", "").trim().toUpperCase(Locale.ROOT);
        if (limpio.length() < 2 || limpio.length() > 9) {
            return false;
        }
        String cuerpo = limpio.substring(0, limpio.length() - 1);
        char digito = limpio.charAt(limpio.length() - 1);
        if (!cuerpo.chars().allMatch(Character::isDigit)) {
            return false;
        }
        int suma = 0;
        int factor = 2;
        for (int i = cuerpo.length() - 1; i >= 0; i--) {
            suma += (cuerpo.charAt(i) - '0') * factor;
            factor = factor == 7 ? 2 : factor + 1;
        }
        int resto = 11 - (suma % 11);
        char esperado = resto == 11 ? '0' : resto == 10 ? 'K' : (char) ('0' + resto);
        return digito == esperado;
    }

    public static String formatear(String rut) {
        String limpio = rut.replace(".", "").replace("-", "").trim().toUpperCase(Locale.ROOT);
        String cuerpo = limpio.substring(0, limpio.length() - 1);
        StringBuilder conPuntos = new StringBuilder();
        for (int i = 0; i < cuerpo.length(); i++) {
            if (i > 0 && (cuerpo.length() - i) % 3 == 0) {
                conPuntos.append('.');
            }
            conPuntos.append(cuerpo.charAt(i));
        }
        return conPuntos + "-" + limpio.charAt(limpio.length() - 1);
    }
}
