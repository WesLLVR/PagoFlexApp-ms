package cl.duocuc.usuarios.dto;

public record RegistroUsuarioRequest(
        Long adminId,
        String nombre,
        String rut,
        String correo,
        String telefono,
        String rol,
        Long empresaId,
        String cargo
) {
}
