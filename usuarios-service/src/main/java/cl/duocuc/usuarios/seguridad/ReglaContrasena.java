package cl.duocuc.usuarios.seguridad;

public enum ReglaContrasena {

    LARGO("Debe tener entre 8 y 64 caracteres") {
        @Override
        public boolean cumple(String contrasena) {
            return contrasena.length() >= 8 && contrasena.length() <= 64;
        }
    },
    MAYUSCULA("Debe incluir al menos una letra mayúscula") {
        @Override
        public boolean cumple(String contrasena) {
            return contrasena.chars().anyMatch(Character::isUpperCase);
        }
    },
    MINUSCULA("Debe incluir al menos una letra minúscula") {
        @Override
        public boolean cumple(String contrasena) {
            return contrasena.chars().anyMatch(Character::isLowerCase);
        }
    },
    NUMERO("Debe incluir al menos un número") {
        @Override
        public boolean cumple(String contrasena) {
            return contrasena.chars().anyMatch(Character::isDigit);
        }
    },
    ESPECIAL("Debe incluir al menos un carácter especial (por ejemplo # $ % & *)") {
        @Override
        public boolean cumple(String contrasena) {
            return contrasena.chars().anyMatch(c -> !Character.isLetterOrDigit(c) && !Character.isWhitespace(c));
        }
    },
    SIN_ESPACIOS("No puede tener espacios") {
        @Override
        public boolean cumple(String contrasena) {
            return contrasena.chars().noneMatch(Character::isWhitespace);
        }
    };

    private final String descripcion;

    ReglaContrasena(String descripcion) {
        this.descripcion = descripcion;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public abstract boolean cumple(String contrasena);
}
