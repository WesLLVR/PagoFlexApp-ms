package cl.duocuc.reportes.model;

public enum EstadoReporte {
    ABIERTO("Abierto"),
    EN_GESTION("En gestión"),
    ESPERANDO_USUARIO("Esperando respuesta"),
    RESUELTO("Resuelto"),
    CERRADO("Cerrado");

    private final String etiqueta;

    EstadoReporte(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }
}
