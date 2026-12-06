package cl.duocuc.usuarios.service;

import cl.duocuc.usuarios.dto.AccionAdminRequest;
import cl.duocuc.usuarios.dto.ActualizarPerfilRequest;
import cl.duocuc.usuarios.dto.CambiarContrasenaRequest;
import cl.duocuc.usuarios.dto.CambiarEstadoRequest;
import cl.duocuc.usuarios.dto.CrearPersonaRequest;
import cl.duocuc.usuarios.dto.LoginRequest;
import cl.duocuc.usuarios.dto.PaginaResponse;
import cl.duocuc.usuarios.dto.RecuperarResponse;
import cl.duocuc.usuarios.dto.RegistroUsuarioRequest;
import cl.duocuc.usuarios.dto.RestablecerRequest;
import cl.duocuc.usuarios.dto.UsuarioResponse;
import cl.duocuc.usuarios.model.Rol;
import cl.duocuc.usuarios.model.Usuario;
import cl.duocuc.usuarios.repository.UsuarioRepository;
import cl.duocuc.usuarios.seguridad.PoliticaContrasena;
import cl.duocuc.usuarios.seguridad.Rut;
import cl.duocuc.usuarios.util.Paginacion;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class UsuarioService {

    private static final int MINUTOS_VIGENCIA_CODIGO = 15;
    private static final int MAXIMO_INTENTOS_LOGIN = 5;
    private static final int MINUTOS_BLOQUEO = 15;
    private static final int MAXIMO_INTENTOS_CODIGO = 5;
    private static final Pattern FORMATO_CORREO = Pattern.compile("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)*\\.[A-Za-z]{2,}$");
    private static final String SOLO_ADMINISTRADOR = "Solo un administrador de PagoFlex puede hacer esta acción";

    private final UsuarioRepository usuarioRepository;
    private final AlmacenamientoService almacenamientoService;
    private final CorreoService correoService;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom aleatorio = new SecureRandom();

    public PaginaResponse<UsuarioResponse> listar(String buscar, String rol, int pagina, int tamano) {
        List<UsuarioResponse> filtrados = usuarioRepository.findAllByOrderByNombreAsc().stream()
                .filter(u -> vacio(rol) || u.getRol().name().equalsIgnoreCase(rol))
                .filter(u -> vacio(buscar) || contiene(u.getNombre(), buscar) || contiene(u.getRut(), buscar)
                        || contiene(u.getCorreo(), buscar))
                .map(this::aRespuesta)
                .toList();
        return Paginacion.paginar(filtrados, pagina, tamano);
    }

    public UsuarioResponse obtener(Long id) {
        return aRespuesta(buscar(id));
    }

    public UsuarioResponse buscarPorRut(String rut) {
        String normalizado = rut == null ? "" : rut.trim().toUpperCase(Locale.ROOT);
        if (Rut.valido(normalizado)) {
            normalizado = Rut.formatear(normalizado);
        }
        return usuarioRepository.findByRut(normalizado)
                .map(this::aRespuesta)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No hay una persona con ese RUT"));
    }

    public UsuarioResponse crearPersona(CrearPersonaRequest datos) {
        String rut = validarPersona(datos.nombre(), datos.rut(), datos.correo(), datos.telefono());
        Usuario nuevo = Usuario.builder()
                .nombre(datos.nombre().trim())
                .rut(rut)
                .correo(datos.correo().trim().toLowerCase(Locale.ROOT))
                .telefono(datos.telefono().trim())
                .rol(Rol.USUARIO_FINAL)
                .build();
        return aRespuesta(crearConClaveTemporal(nuevo));
    }

    public UsuarioResponse registrar(RegistroUsuarioRequest datos) {
        validarAdministrador(datos.adminId());
        Rol rol = convertirRol(datos.rol());
        String rut = validarPersona(datos.nombre(), datos.rut(), datos.correo(), datos.telefono());
        if (rol == Rol.EJECUTIVO && datos.empresaId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Elige la empresa a la que pertenece el ejecutivo");
        }
        String cargo = vacio(datos.cargo()) ? null : datos.cargo().trim();
        if (cargo != null && cargo.length() > 60) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El cargo puede tener máximo 60 caracteres");
        }

        Usuario nuevo = Usuario.builder()
                .nombre(datos.nombre().trim())
                .rut(rut)
                .correo(datos.correo().trim().toLowerCase(Locale.ROOT))
                .telefono(datos.telefono().trim())
                .rol(rol)
                .empresaId(rol == Rol.EJECUTIVO ? datos.empresaId() : null)
                .cargo(rol == Rol.USUARIO_FINAL ? null : cargo)
                .build();
        return aRespuesta(crearConClaveTemporal(nuevo));
    }

    public UsuarioResponse cambiarEstado(Long id, CambiarEstadoRequest datos) {
        validarAdministrador(datos.adminId());
        if (datos.activo() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indica si la cuenta queda activa o desactivada");
        }
        if (id.equals(datos.adminId()) && !datos.activo()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No puedes desactivar tu propia cuenta");
        }
        Usuario usuario = buscar(id);
        usuario.setActivo(datos.activo());
        usuario.setIntentosFallidos(0);
        usuario.setBloqueadoHasta(null);
        return aRespuesta(usuarioRepository.save(usuario));
    }

    public UsuarioResponse reenviarClaveTemporal(Long id, AccionAdminRequest datos) {
        validarAdministrador(datos.adminId());
        Usuario usuario = buscar(id);
        if (!usuario.isActivo()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Activa la cuenta antes de enviarle una contraseña");
        }
        String anterior = usuario.getContrasena();
        boolean debiaCambiar = usuario.isDebeCambiarContrasena();
        String clave = PoliticaContrasena.generarTemporal(aleatorio);
        usuario.setContrasena(passwordEncoder.encode(clave));
        usuario.setDebeCambiarContrasena(true);
        usuario.setIntentosFallidos(0);
        usuario.setBloqueadoHasta(null);
        Usuario guardado = usuarioRepository.save(usuario);
        try {
            correoService.enviarClaveTemporal(guardado, clave);
        } catch (ResponseStatusException e) {
            guardado.setContrasena(anterior);
            guardado.setDebeCambiarContrasena(debiaCambiar);
            usuarioRepository.save(guardado);
            throw e;
        }
        return aRespuesta(guardado);
    }

    public UsuarioResponse iniciarSesion(LoginRequest datos) {
        if (vacio(datos.correo()) || vacio(datos.contrasena())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ingresa tu correo y tu contraseña");
        }
        Usuario usuario = usuarioRepository.findByCorreoIgnoreCase(datos.correo().trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Correo o contraseña incorrectos"));

        LocalDateTime ahora = LocalDateTime.now();
        if (usuario.getBloqueadoHasta() != null && usuario.getBloqueadoHasta().isAfter(ahora)) {
            long minutos = Math.max(1, Duration.between(ahora, usuario.getBloqueadoHasta()).toMinutes() + 1);
            throw new ResponseStatusException(HttpStatus.LOCKED,
                    "Tu cuenta está bloqueada por intentos fallidos. Intenta en " + minutos
                            + " minutos o recupera tu contraseña");
        }

        if (!coincide(datos.contrasena(), usuario)) {
            int intentos = usuario.getIntentosFallidos() + 1;
            if (intentos >= MAXIMO_INTENTOS_LOGIN) {
                usuario.setIntentosFallidos(0);
                usuario.setBloqueadoHasta(ahora.plusMinutes(MINUTOS_BLOQUEO));
                usuarioRepository.save(usuario);
                throw new ResponseStatusException(HttpStatus.LOCKED,
                        "Superaste los " + MAXIMO_INTENTOS_LOGIN + " intentos. Tu cuenta quedó bloqueada por "
                                + MINUTOS_BLOQUEO + " minutos");
            }
            usuario.setIntentosFallidos(intentos);
            usuarioRepository.save(usuario);
            int quedan = MAXIMO_INTENTOS_LOGIN - intentos;
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Correo o contraseña incorrectos. Te " + (quedan == 1 ? "queda 1 intento" : "quedan " + quedan + " intentos"));
        }

        if (!usuario.isActivo()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Tu cuenta está desactivada. Contacta al administrador de PagoFlex");
        }

        usuario.setIntentosFallidos(0);
        usuario.setBloqueadoHasta(null);
        return aRespuesta(usuarioRepository.save(usuario));
    }

    public RecuperarResponse recuperar(String correo) {
        if (vacio(correo)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ingresa tu correo");
        }
        validarCorreo(correo);
        String limpio = correo.trim().toLowerCase(Locale.ROOT);
        usuarioRepository.findByCorreoIgnoreCase(limpio)
                .filter(Usuario::isActivo)
                .ifPresent(this::enviarCodigo);
        return new RecuperarResponse(ocultarCorreo(limpio), MINUTOS_VIGENCIA_CODIGO);
    }

    public void restablecer(RestablecerRequest datos) {
        if (vacio(datos.correo()) || vacio(datos.codigo())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ingresa tu correo y el código que te enviamos");
        }
        Usuario usuario = usuarioRepository.findByCorreoIgnoreCase(datos.correo().trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "El código no es válido o ya venció. Solicita uno nuevo"));

        if (usuario.getCodigoRecuperacion() == null || usuario.getVencimientoCodigo() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El código no es válido o ya venció. Solicita uno nuevo");
        }
        if (usuario.getVencimientoCodigo().isBefore(LocalDateTime.now())) {
            limpiarCodigo(usuario);
            usuarioRepository.save(usuario);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El código venció, solicita uno nuevo");
        }
        if (!usuario.getCodigoRecuperacion().equals(datos.codigo().trim())) {
            int intentos = usuario.getIntentosCodigo() + 1;
            if (intentos >= MAXIMO_INTENTOS_CODIGO) {
                limpiarCodigo(usuario);
                usuarioRepository.save(usuario);
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Ingresaste un código incorrecto demasiadas veces. Solicita uno nuevo");
            }
            usuario.setIntentosCodigo(intentos);
            usuarioRepository.save(usuario);
            int quedan = MAXIMO_INTENTOS_CODIGO - intentos;
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El código no es correcto. Te " + (quedan == 1 ? "queda 1 intento" : "quedan " + quedan + " intentos"));
        }

        PoliticaContrasena.validar(datos.nueva());
        if (coincide(datos.nueva(), usuario)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La nueva contraseña debe ser distinta a la anterior");
        }

        usuario.setContrasena(passwordEncoder.encode(datos.nueva()));
        usuario.setDebeCambiarContrasena(false);
        usuario.setIntentosFallidos(0);
        usuario.setBloqueadoHasta(null);
        limpiarCodigo(usuario);
        usuarioRepository.save(usuario);
    }

    public UsuarioResponse actualizarPerfil(Long id, ActualizarPerfilRequest datos) {
        Usuario usuario = buscar(id);

        validarNombre(datos.nombre());
        validarCorreo(datos.correo());
        if (!vacio(datos.telefono())) {
            validarTelefono(datos.telefono());
        }
        if (!vacio(datos.comuna()) && datos.comuna().trim().length() > 60) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La comuna puede tener máximo 60 caracteres");
        }
        if (usuarioRepository.existsByCorreoIgnoreCaseAndIdNot(datos.correo().trim(), id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ese correo ya está registrado");
        }

        usuario.setNombre(datos.nombre().trim());
        usuario.setCorreo(datos.correo().trim().toLowerCase(Locale.ROOT));
        usuario.setTelefono(vacio(datos.telefono()) ? null : datos.telefono().trim());
        usuario.setComuna(vacio(datos.comuna()) ? null : datos.comuna().trim());
        return aRespuesta(usuarioRepository.save(usuario));
    }

    public void cambiarContrasena(Long id, CambiarContrasenaRequest datos) {
        Usuario usuario = buscar(id);

        if (vacio(datos.actual())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ingresa tu contraseña actual");
        }
        if (!coincide(datos.actual(), usuario)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "La contraseña actual es incorrecta");
        }
        PoliticaContrasena.validar(datos.nueva());
        if (datos.nueva().equals(datos.actual())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La nueva contraseña debe ser distinta a la actual");
        }

        usuario.setContrasena(passwordEncoder.encode(datos.nueva()));
        usuario.setDebeCambiarContrasena(false);
        usuarioRepository.save(usuario);
    }

    public UsuarioResponse subirAvatar(Long id, MultipartFile archivo) {
        Usuario usuario = buscar(id);
        String anterior = usuario.getAvatar();

        usuario.setAvatar(almacenamientoService.guardar(archivo));
        Usuario guardado = usuarioRepository.save(usuario);

        almacenamientoService.eliminar(anterior);
        return aRespuesta(guardado);
    }

    public byte[] obtenerAvatar(Long id) {
        Usuario usuario = buscar(id);
        if (usuario.getAvatar() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "El usuario no tiene foto");
        }
        return almacenamientoService.leer(usuario.getAvatar());
    }

    public UsuarioResponse eliminarAvatar(Long id) {
        Usuario usuario = buscar(id);
        String anterior = usuario.getAvatar();
        usuario.setAvatar(null);
        Usuario guardado = usuarioRepository.save(usuario);
        almacenamientoService.eliminar(anterior);
        return aRespuesta(guardado);
    }

    public void eliminar(Long id) {
        Usuario usuario = buscar(id);
        usuarioRepository.delete(usuario);
        almacenamientoService.eliminar(usuario.getAvatar());
    }

    public boolean esHash(String valor) {
        return valor != null && valor.startsWith("$2") && valor.length() == 60;
    }

    private Usuario crearConClaveTemporal(Usuario nuevo) {
        String clave = PoliticaContrasena.generarTemporal(aleatorio);
        nuevo.setContrasena(passwordEncoder.encode(clave));
        nuevo.setDebeCambiarContrasena(true);
        Usuario guardado = usuarioRepository.save(nuevo);
        try {
            correoService.enviarClaveTemporal(guardado, clave);
        } catch (ResponseStatusException e) {
            usuarioRepository.delete(guardado);
            throw e;
        }
        return guardado;
    }

    private void enviarCodigo(Usuario usuario) {
        String codigo = String.format(Locale.ROOT, "%06d", aleatorio.nextInt(1_000_000));
        usuario.setCodigoRecuperacion(codigo);
        usuario.setVencimientoCodigo(LocalDateTime.now().plusMinutes(MINUTOS_VIGENCIA_CODIGO));
        usuario.setIntentosCodigo(0);
        usuarioRepository.save(usuario);
        try {
            correoService.enviarCodigoRecuperacion(usuario, codigo, MINUTOS_VIGENCIA_CODIGO);
        } catch (ResponseStatusException e) {
            limpiarCodigo(usuario);
            usuarioRepository.save(usuario);
            throw e;
        }
    }

    private void limpiarCodigo(Usuario usuario) {
        usuario.setCodigoRecuperacion(null);
        usuario.setVencimientoCodigo(null);
        usuario.setIntentosCodigo(0);
    }

    private boolean coincide(String contrasena, Usuario usuario) {
        String guardada = usuario.getContrasena();
        if (guardada == null || contrasena == null) {
            return false;
        }
        if (esHash(guardada)) {
            return passwordEncoder.matches(contrasena, guardada);
        }
        boolean iguales = guardada.equals(contrasena);
        if (iguales) {
            usuario.setContrasena(passwordEncoder.encode(contrasena));
        }
        return iguales;
    }

    private void validarAdministrador(Long adminId) {
        Usuario admin = adminId == null ? null : usuarioRepository.findById(adminId).orElse(null);
        if (admin == null || admin.getRol() != Rol.ADMINISTRADOR || !admin.isActivo()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, SOLO_ADMINISTRADOR);
        }
    }

    private Rol convertirRol(String rol) {
        if (vacio(rol)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Elige el rol del usuario");
        }
        try {
            return Rol.valueOf(rol.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El rol no es válido");
        }
    }

    private String validarPersona(String nombre, String rut, String correo, String telefono) {
        validarNombre(nombre);
        if (vacio(rut)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El RUT es obligatorio");
        }
        if (!Rut.valido(rut)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El RUT no es válido");
        }
        validarCorreo(correo);
        validarTelefono(telefono);
        String formateado = Rut.formatear(rut);
        if (usuarioRepository.existsByRut(formateado)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ese RUT ya está registrado");
        }
        if (usuarioRepository.existsByCorreoIgnoreCase(correo.trim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ese correo ya está registrado");
        }
        return formateado;
    }

    private void validarNombre(String nombre) {
        if (vacio(nombre)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre es obligatorio");
        }
        String limpio = nombre.trim();
        if (limpio.length() < 3 || limpio.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Escribe el nombre completo (entre 3 y 100 caracteres)");
        }
        if (!limpio.chars().allMatch(c -> Character.isLetter(c) || c == ' ' || c == '\'' || c == '-')) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre solo puede tener letras y espacios");
        }
    }

    private void validarCorreo(String correo) {
        if (vacio(correo)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El correo es obligatorio");
        }
        String limpio = correo.trim();
        if (limpio.length() > 100 || !FORMATO_CORREO.matcher(limpio).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ingresa un correo válido");
        }
    }

    private void validarTelefono(String telefono) {
        String digitos = telefono == null ? "" : telefono.replace(" ", "").replace("+56", "");
        if (digitos.length() != 9 || !digitos.chars().allMatch(Character::isDigit)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El teléfono debe tener 9 dígitos");
        }
    }

    private String ocultarCorreo(String correo) {
        int arroba = correo.indexOf('@');
        if (arroba <= 1) {
            return correo;
        }
        return correo.charAt(0) + "*".repeat(arroba - 1) + correo.substring(arroba);
    }

    private Usuario buscar(Long id) {
        return usuarioRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));
    }

    private UsuarioResponse aRespuesta(Usuario usuario) {
        return new UsuarioResponse(
                usuario.getId(),
                usuario.getNombre(),
                usuario.getRut(),
                usuario.getCorreo(),
                usuario.getTelefono(),
                usuario.getComuna(),
                usuario.getRol().name(),
                usuario.getRol().getEtiqueta(),
                usuario.getEmpresaId(),
                usuario.getCargo(),
                urlAvatar(usuario),
                usuario.isActivo(),
                usuario.isDebeCambiarContrasena()
        );
    }

    private String urlAvatar(Usuario usuario) {
        if (usuario.getAvatar() == null) {
            return null;
        }
        return ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/usuarios/" + usuario.getId() + "/avatar")
                .queryParam("v", usuario.getAvatar())
                .toUriString();
    }

    private boolean contiene(String texto, String buscado) {
        return texto != null && texto.toLowerCase(Locale.ROOT).contains(buscado.trim().toLowerCase(Locale.ROOT));
    }

    private boolean vacio(String texto) {
        return texto == null || texto.isBlank();
    }
}
