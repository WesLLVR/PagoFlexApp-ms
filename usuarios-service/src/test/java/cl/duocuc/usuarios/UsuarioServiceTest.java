package cl.duocuc.usuarios;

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
import cl.duocuc.usuarios.service.AlmacenamientoService;
import cl.duocuc.usuarios.service.CorreoService;
import cl.duocuc.usuarios.service.UsuarioService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UsuarioServiceTest {

    private static final String CLAVE = "PagoFlex#2026";
    private static final String NUEVA = "Segura#2027";

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private AlmacenamientoService almacenamientoService;

    @Mock
    private CorreoService correoService;

    private final PasswordEncoder cifrador = new BCryptPasswordEncoder(4);

    private UsuarioService usuarioService;

    @BeforeEach
    void preparar() {
        usuarioService = new UsuarioService(usuarioRepository, almacenamientoService, correoService, cifrador);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
    }

    @AfterEach
    void limpiarPeticion() {
        RequestContextHolder.resetRequestAttributes();
    }

    private Usuario camila() {
        return Usuario.builder()
                .id(1L).nombre("Camila Rojas").rut("15.834.207-3").correo("camila@pagoflex.cl")
                .contrasena(cifrador.encode(CLAVE)).rol(Rol.USUARIO_FINAL)
                .build();
    }

    private Usuario andres() {
        return Usuario.builder()
                .id(9L).nombre("Andrés Lagos").rut("16.248.317-K").correo("andres@pagoflex.cl")
                .contrasena(cifrador.encode(CLAVE)).rol(Rol.AGENTE).cargo("Soporte")
                .build();
    }

    private Usuario administradora() {
        return Usuario.builder()
                .id(21L).nombre("Carolina Vega").rut("16.123.456-7").correo("admin@pagoflex.cl")
                .contrasena(cifrador.encode(CLAVE)).rol(Rol.ADMINISTRADOR)
                .build();
    }

    private void devolverAlGuardar() {
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocacion -> invocacion.getArgument(0));
    }

    private HttpStatus estado(org.junit.jupiter.api.function.Executable accion) {
        return (HttpStatus) assertThrows(ResponseStatusException.class, accion).getStatusCode();
    }

    private String claveEnviada() {
        ArgumentCaptor<String> clave = ArgumentCaptor.forClass(String.class);
        verify(correoService).enviarClaveTemporal(any(Usuario.class), clave.capture());
        return clave.getValue();
    }

    private RegistroUsuarioRequest registro(String rol, Long empresaId) {
        return new RegistroUsuarioRequest(21L, "Pedro Rivas", "13.579.246-2", "pedro@pagoflex.cl", "912345678", rol, empresaId, null);
    }

    @Test
    void listar_filtraPorRolYBusqueda() {
        when(usuarioRepository.findAllByOrderByNombreAsc()).thenReturn(List.of(andres(), camila()));

        PaginaResponse<UsuarioResponse> agentes = usuarioService.listar(null, "agente", 0, 10);
        PaginaResponse<UsuarioResponse> porCorreo = usuarioService.listar("CAMILA@", null, 0, 10);

        assertEquals(1, agentes.totalElementos());
        assertEquals("Andrés Lagos", agentes.contenido().get(0).nombre());
        assertEquals("Camila Rojas", porCorreo.contenido().get(0).nombre());
    }

    @Test
    void obtener_usuarioQueNoExiste_responde404() {
        when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> usuarioService.obtener(99L));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    }

    @Test
    void buscarPorRut_normalizaElRutYLoEncuentra() {
        when(usuarioRepository.findByRut("16.248.317-K")).thenReturn(Optional.of(andres()));

        UsuarioResponse respuesta = usuarioService.buscarPorRut(" 16.248.317-k ");

        assertEquals("Agente PagoFlex", respuesta.rolNombre());
    }

    @Test
    void buscarPorRut_inexistente_responde404() {
        when(usuarioRepository.findByRut("11.111.111-1")).thenReturn(Optional.empty());

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> usuarioService.buscarPorRut("11.111.111-1"));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    }

    @Test
    void actualizarPerfil_guardaLosDatosLimpios() {
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(camila()));
        devolverAlGuardar();

        UsuarioResponse respuesta = usuarioService.actualizarPerfil(1L,
                new ActualizarPerfilRequest("Camila Andrea Rojas", "CAMILA@pagoflex.cl", " ", " Maipú "));

        assertEquals("Camila Andrea Rojas", respuesta.nombre());
        assertEquals("camila@pagoflex.cl", respuesta.correo());
        assertNull(respuesta.telefono());
        assertEquals("Maipú", respuesta.comuna());
    }

    @Test
    void actualizarPerfil_conErrores_noGuarda() {
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(camila()));
        when(usuarioRepository.existsByCorreoIgnoreCaseAndIdNot("andres@pagoflex.cl", 1L)).thenReturn(true);

        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class, () -> usuarioService.actualizarPerfil(1L,
                new ActualizarPerfilRequest("Ca", "camila@pagoflex.cl", null, null))).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class, () -> usuarioService.actualizarPerfil(1L,
                new ActualizarPerfilRequest("Camila Rojas", "camila@pagoflex.cl", "12ab", null))).getStatusCode());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class, () -> usuarioService.actualizarPerfil(1L,
                new ActualizarPerfilRequest("Camila Rojas", "andres@pagoflex.cl", "+56 9 1234 5678", null))).getStatusCode());
        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    @Test
    void subirAvatar_guardaLaFotoNuevaYBorraLaAnterior() {
        Usuario usuario = camila();
        usuario.setAvatar("vieja.jpg");
        MockMultipartFile foto = new MockMultipartFile("archivo", "foto.jpg", "image/jpeg", new byte[]{1, 2});
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));
        when(almacenamientoService.guardar(foto)).thenReturn("nueva.jpg");
        devolverAlGuardar();

        UsuarioResponse respuesta = usuarioService.subirAvatar(1L, foto);

        assertTrue(respuesta.avatarUrl().endsWith("/api/usuarios/1/avatar?v=nueva.jpg"));
        verify(almacenamientoService).eliminar("vieja.jpg");
    }

    @Test
    void obtenerAvatar_devuelveLosBytesOResponde404() {
        Usuario conFoto = camila();
        conFoto.setAvatar("foto.jpg");
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(conFoto));
        when(usuarioRepository.findById(9L)).thenReturn(Optional.of(andres()));
        when(almacenamientoService.leer("foto.jpg")).thenReturn(new byte[]{7});

        assertArrayEquals(new byte[]{7}, usuarioService.obtenerAvatar(1L));
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> usuarioService.obtenerAvatar(9L)).getStatusCode());
    }

    @Test
    void eliminarAvatar_quitaLaFoto() {
        Usuario usuario = camila();
        usuario.setAvatar("foto.jpg");
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));
        devolverAlGuardar();

        UsuarioResponse respuesta = usuarioService.eliminarAvatar(1L);

        assertNull(respuesta.avatarUrl());
        verify(almacenamientoService).eliminar("foto.jpg");
    }

    @Test
    void eliminar_borraElUsuario() {
        Usuario usuario = camila();
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));

        usuarioService.eliminar(1L);

        verify(usuarioRepository).delete(usuario);
    }
    @Test
    void crearPersona_generaClaveTemporalCifradaYLaEnviaPorCorreo() {
        devolverAlGuardar();

        UsuarioResponse respuesta = usuarioService.crearPersona(
                new CrearPersonaRequest(" Ana Torres ", "198765430", "ANA@pagoflex.cl", "912345678"));

        String clave = claveEnviada();
        ArgumentCaptor<Usuario> guardado = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).save(guardado.capture());
        assertEquals("19.876.543-0", respuesta.rut());
        assertEquals("ana@pagoflex.cl", respuesta.correo());
        assertTrue(respuesta.debeCambiarContrasena());
        assertEquals(12, clave.length());
        assertTrue(PoliticaContrasena.incumplidas(clave).isEmpty());
        assertNotEquals(clave, guardado.getValue().getContrasena());
        assertTrue(cifrador.matches(clave, guardado.getValue().getContrasena()));
    }

    @Test
    void crearPersona_validaNombreRutCorreoYTelefono() {
        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.crearPersona(
                new CrearPersonaRequest("Ana 123", "19.876.543-0", "ana@pagoflex.cl", "912345678"))));
        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.crearPersona(
                new CrearPersonaRequest("Ana Torres", "19.876.543-1", "ana@pagoflex.cl", "912345678"))));
        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.crearPersona(
                new CrearPersonaRequest("Ana Torres", "", "ana@pagoflex.cl", "912345678"))));
        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.crearPersona(
                new CrearPersonaRequest("Ana Torres", "19.876.543-0", "ana@", "912345678"))));
        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.crearPersona(
                new CrearPersonaRequest("Ana Torres", "19.876.543-0", "ana@pagoflex.cl", "1234"))));
        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.crearPersona(
                new CrearPersonaRequest(" ", "19.876.543-0", "ana@pagoflex.cl", "912345678"))));
        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    @Test
    void crearPersona_conRutOCorreoRepetido_responde409() {
        when(usuarioRepository.existsByRut("15.834.207-3")).thenReturn(true);
        when(usuarioRepository.existsByCorreoIgnoreCase("camila@pagoflex.cl")).thenReturn(true);

        assertEquals(HttpStatus.CONFLICT, estado(() -> usuarioService.crearPersona(
                new CrearPersonaRequest("Camila Rojas", "15.834.207-3", "otra@pagoflex.cl", "912345678"))));
        assertEquals(HttpStatus.CONFLICT, estado(() -> usuarioService.crearPersona(
                new CrearPersonaRequest("Ana Torres", "19.876.543-0", "camila@pagoflex.cl", "912345678"))));
    }

    @Test
    void crearPersona_siElCorreoFalla_noDejaLaCuentaCreada() {
        devolverAlGuardar();
        doThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "No pudimos enviar el correo"))
                .when(correoService).enviarClaveTemporal(any(Usuario.class), anyString());

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, estado(() -> usuarioService.crearPersona(
                new CrearPersonaRequest("Ana Torres", "19.876.543-0", "ana@pagoflex.cl", "912345678"))));
        verify(usuarioRepository).delete(any(Usuario.class));
    }

    @Test
    void registrar_soloLoPuedeHacerUnAdministradorActivo() {
        when(usuarioRepository.findById(21L)).thenReturn(Optional.of(andres()));
        assertEquals(HttpStatus.FORBIDDEN, estado(() -> usuarioService.registrar(registro("AGENTE", null))));

        Usuario inactiva = administradora();
        inactiva.setActivo(false);
        when(usuarioRepository.findById(21L)).thenReturn(Optional.of(inactiva));
        assertEquals(HttpStatus.FORBIDDEN, estado(() -> usuarioService.registrar(registro("AGENTE", null))));

        assertEquals(HttpStatus.FORBIDDEN, estado(() -> usuarioService.registrar(
                new RegistroUsuarioRequest(null, "Pedro Rivas", "13.579.246-2", "pedro@pagoflex.cl", "912345678", "AGENTE", null, null))));
    }

    @Test
    void registrar_validaRolEmpresaYCargo() {
        when(usuarioRepository.findById(21L)).thenReturn(Optional.of(administradora()));

        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.registrar(registro(null, null))));
        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.registrar(registro("JEFE", null))));
        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.registrar(registro("EJECUTIVO", null))));
        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.registrar(new RegistroUsuarioRequest(
                21L, "Pedro Rivas", "13.579.246-2", "pedro@pagoflex.cl", "912345678", "AGENTE", null, "x".repeat(61)))));
    }

    @Test
    void registrar_ejecutivoQuedaConEmpresaCargoYClaveTemporal() {
        when(usuarioRepository.findById(21L)).thenReturn(Optional.of(administradora()));
        devolverAlGuardar();

        UsuarioResponse ejecutivo = usuarioService.registrar(new RegistroUsuarioRequest(
                21L, "Pedro Rivas", "135792462", "pedro@pagoflex.cl", "+56 912345678", "ejecutivo", 3L, " Cobranza "));

        assertEquals("EJECUTIVO", ejecutivo.rol());
        assertEquals(3L, ejecutivo.empresaId());
        assertEquals("Cobranza", ejecutivo.cargo());
        assertTrue(ejecutivo.debeCambiarContrasena());
        assertTrue(ejecutivo.activo());
        assertEquals(12, claveEnviada().length());
    }

    @Test
    void registrar_clienteNoGuardaEmpresaNiCargo() {
        when(usuarioRepository.findById(21L)).thenReturn(Optional.of(administradora()));
        devolverAlGuardar();

        UsuarioResponse cliente = usuarioService.registrar(new RegistroUsuarioRequest(
                21L, "Pedro Rivas", "13.579.246-2", "pedro@pagoflex.cl", "912345678", "USUARIO_FINAL", 3L, "Gerente"));

        assertNull(cliente.empresaId());
        assertNull(cliente.cargo());
    }

    @Test
    void cambiarEstado_desactivaYReactivaPeroNoASiMismo() {
        when(usuarioRepository.findById(21L)).thenReturn(Optional.of(administradora()));
        Usuario bloqueado = andres();
        bloqueado.setIntentosFallidos(3);
        bloqueado.setBloqueadoHasta(LocalDateTime.now().plusMinutes(10));
        when(usuarioRepository.findById(9L)).thenReturn(Optional.of(bloqueado));
        devolverAlGuardar();

        assertFalse(usuarioService.cambiarEstado(9L, new CambiarEstadoRequest(21L, false)).activo());
        assertTrue(usuarioService.cambiarEstado(9L, new CambiarEstadoRequest(21L, true)).activo());
        assertEquals(0, bloqueado.getIntentosFallidos());
        assertNull(bloqueado.getBloqueadoHasta());

        assertEquals(HttpStatus.CONFLICT, estado(() -> usuarioService.cambiarEstado(21L, new CambiarEstadoRequest(21L, false))));
        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.cambiarEstado(9L, new CambiarEstadoRequest(21L, null))));
    }

    @Test
    void reenviarClaveTemporal_reemplazaLaClaveYObligaACambiarla() {
        when(usuarioRepository.findById(21L)).thenReturn(Optional.of(administradora()));
        Usuario agente = andres();
        when(usuarioRepository.findById(9L)).thenReturn(Optional.of(agente));
        devolverAlGuardar();

        UsuarioResponse respuesta = usuarioService.reenviarClaveTemporal(9L, new AccionAdminRequest(21L));

        assertTrue(respuesta.debeCambiarContrasena());
        assertTrue(cifrador.matches(claveEnviada(), agente.getContrasena()));
        assertFalse(cifrador.matches(CLAVE, agente.getContrasena()));
    }

    @Test
    void reenviarClaveTemporal_aCuentaInactivaOConCorreoCaido_noCambiaNada() {
        when(usuarioRepository.findById(21L)).thenReturn(Optional.of(administradora()));
        Usuario inactivo = andres();
        inactivo.setActivo(false);
        when(usuarioRepository.findById(9L)).thenReturn(Optional.of(inactivo));
        assertEquals(HttpStatus.CONFLICT, estado(() -> usuarioService.reenviarClaveTemporal(9L, new AccionAdminRequest(21L))));

        Usuario agente = andres();
        String anterior = agente.getContrasena();
        when(usuarioRepository.findById(9L)).thenReturn(Optional.of(agente));
        devolverAlGuardar();
        doThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "sin correo"))
                .when(correoService).enviarClaveTemporal(any(Usuario.class), anyString());

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, estado(() -> usuarioService.reenviarClaveTemporal(9L, new AccionAdminRequest(21L))));
        assertEquals(anterior, agente.getContrasena());
        assertFalse(agente.isDebeCambiarContrasena());
    }

    @Test
    void iniciarSesion_conClaveCorrecta_reiniciaLosIntentos() {
        Usuario usuario = camila();
        usuario.setIntentosFallidos(2);
        when(usuarioRepository.findByCorreoIgnoreCase("camila@pagoflex.cl")).thenReturn(Optional.of(usuario));
        devolverAlGuardar();

        UsuarioResponse respuesta = usuarioService.iniciarSesion(new LoginRequest(" camila@pagoflex.cl ", CLAVE));

        assertEquals("Camila Rojas", respuesta.nombre());
        assertEquals(0, usuario.getIntentosFallidos());
    }

    @Test
    void iniciarSesion_avisaCuantosIntentosQuedanYBloqueaAlQuinto() {
        Usuario usuario = camila();
        when(usuarioRepository.findByCorreoIgnoreCase("camila@pagoflex.cl")).thenReturn(Optional.of(usuario));

        for (int intento = 1; intento <= 4; intento++) {
            ResponseStatusException error = assertThrows(ResponseStatusException.class,
                    () -> usuarioService.iniciarSesion(new LoginRequest("camila@pagoflex.cl", "Incorrecta#1")));
            assertEquals(HttpStatus.UNAUTHORIZED, error.getStatusCode());
        }
        ResponseStatusException ultimo = assertThrows(ResponseStatusException.class,
                () -> usuarioService.iniciarSesion(new LoginRequest("camila@pagoflex.cl", "Incorrecta#1")));
        assertEquals(HttpStatus.LOCKED, ultimo.getStatusCode());
        assertNotNull(usuario.getBloqueadoHasta());

        assertEquals(HttpStatus.LOCKED, estado(() -> usuarioService.iniciarSesion(new LoginRequest("camila@pagoflex.cl", CLAVE))));
    }

    @Test
    void iniciarSesion_mensajeConUnIntentoRestante() {
        Usuario usuario = camila();
        usuario.setIntentosFallidos(3);
        when(usuarioRepository.findByCorreoIgnoreCase("camila@pagoflex.cl")).thenReturn(Optional.of(usuario));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> usuarioService.iniciarSesion(new LoginRequest("camila@pagoflex.cl", "otra")));

        assertTrue(error.getReason().endsWith("queda 1 intento"));
    }

    @Test
    void iniciarSesion_cuentaDesactivada_responde403() {
        Usuario usuario = camila();
        usuario.setActivo(false);
        when(usuarioRepository.findByCorreoIgnoreCase("camila@pagoflex.cl")).thenReturn(Optional.of(usuario));

        assertEquals(HttpStatus.FORBIDDEN, estado(() -> usuarioService.iniciarSesion(new LoginRequest("camila@pagoflex.cl", CLAVE))));
    }

    @Test
    void iniciarSesion_sinDatosOCorreoInexistente_falla() {
        when(usuarioRepository.findByCorreoIgnoreCase("nadie@pagoflex.cl")).thenReturn(Optional.empty());

        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.iniciarSesion(new LoginRequest("", null))));
        assertEquals(HttpStatus.UNAUTHORIZED, estado(() -> usuarioService.iniciarSesion(new LoginRequest("nadie@pagoflex.cl", CLAVE))));
    }

    @Test
    void iniciarSesion_claveAntiguaEnTextoPlano_seCifraAlEntrar() {
        Usuario usuario = camila();
        usuario.setContrasena(CLAVE);
        when(usuarioRepository.findByCorreoIgnoreCase("camila@pagoflex.cl")).thenReturn(Optional.of(usuario));
        devolverAlGuardar();

        usuarioService.iniciarSesion(new LoginRequest("camila@pagoflex.cl", CLAVE));

        assertTrue(usuarioService.esHash(usuario.getContrasena()));
        assertFalse(usuarioService.esHash("123456"));
        assertFalse(usuarioService.esHash(null));
    }

    @Test
    void recuperar_enviaElCodigoPorCorreoYNoLoDevuelve() {
        Usuario usuario = camila();
        when(usuarioRepository.findByCorreoIgnoreCase("camila@pagoflex.cl")).thenReturn(Optional.of(usuario));

        RecuperarResponse respuesta = usuarioService.recuperar("Camila@pagoflex.cl");

        ArgumentCaptor<String> codigo = ArgumentCaptor.forClass(String.class);
        verify(correoService).enviarCodigoRecuperacion(eq(usuario), codigo.capture(), eq(15));
        assertEquals("c*****@pagoflex.cl", respuesta.correo());
        assertEquals(15, respuesta.minutosVigencia());
        assertTrue(codigo.getValue().matches("\\d{6}"));
        assertEquals(codigo.getValue(), usuario.getCodigoRecuperacion());
    }

    @Test
    void recuperar_correoInexistente_respondeIgualSinEnviarNada() {
        when(usuarioRepository.findByCorreoIgnoreCase("nadie@pagoflex.cl")).thenReturn(Optional.empty());

        RecuperarResponse respuesta = usuarioService.recuperar("nadie@pagoflex.cl");

        assertEquals("n****@pagoflex.cl", respuesta.correo());
        verify(correoService, never()).enviarCodigoRecuperacion(any(), anyString(), anyInt());
        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.recuperar(" ")));
        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.recuperar("correo-malo")));
    }

    @Test
    void recuperar_siElCorreoFalla_borraElCodigo() {
        Usuario usuario = camila();
        when(usuarioRepository.findByCorreoIgnoreCase("camila@pagoflex.cl")).thenReturn(Optional.of(usuario));
        doThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "sin correo"))
                .when(correoService).enviarCodigoRecuperacion(any(Usuario.class), anyString(), anyInt());

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, estado(() -> usuarioService.recuperar("camila@pagoflex.cl")));
        assertNull(usuario.getCodigoRecuperacion());
    }

    private Usuario conCodigo(String codigo, LocalDateTime vencimiento) {
        Usuario usuario = camila();
        usuario.setCodigoRecuperacion(codigo);
        usuario.setVencimientoCodigo(vencimiento);
        when(usuarioRepository.findByCorreoIgnoreCase("camila@pagoflex.cl")).thenReturn(Optional.of(usuario));
        return usuario;
    }

    @Test
    void restablecer_conCodigoCorrecto_cambiaLaClaveYDesbloquea() {
        Usuario usuario = conCodigo("123456", LocalDateTime.now().plusMinutes(5));
        usuario.setBloqueadoHasta(LocalDateTime.now().plusMinutes(10));
        usuario.setDebeCambiarContrasena(true);

        usuarioService.restablecer(new RestablecerRequest("camila@pagoflex.cl", " 123456 ", NUEVA));

        assertTrue(cifrador.matches(NUEVA, usuario.getContrasena()));
        assertNull(usuario.getCodigoRecuperacion());
        assertNull(usuario.getBloqueadoHasta());
        assertFalse(usuario.isDebeCambiarContrasena());
    }

    @Test
    void restablecer_codigoIncorrecto_descuentaIntentosYAlQuintoLoAnula() {
        Usuario usuario = conCodigo("123456", LocalDateTime.now().plusMinutes(5));

        for (int intento = 1; intento <= 4; intento++) {
            ResponseStatusException error = assertThrows(ResponseStatusException.class,
                    () -> usuarioService.restablecer(new RestablecerRequest("camila@pagoflex.cl", "000000", NUEVA)));
            assertTrue(error.getReason().contains("El código no es correcto"));
        }
        ResponseStatusException ultimo = assertThrows(ResponseStatusException.class,
                () -> usuarioService.restablecer(new RestablecerRequest("camila@pagoflex.cl", "000000", NUEVA)));
        assertTrue(ultimo.getReason().contains("demasiadas veces"));
        assertNull(usuario.getCodigoRecuperacion());
    }

    @Test
    void restablecer_codigoVencidoOInexistente_responde400() {
        conCodigo("123456", LocalDateTime.now().minusMinutes(1));
        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.restablecer(
                new RestablecerRequest("camila@pagoflex.cl", "123456", NUEVA))));

        conCodigo(null, null);
        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.restablecer(
                new RestablecerRequest("camila@pagoflex.cl", "123456", NUEVA))));

        when(usuarioRepository.findByCorreoIgnoreCase("nadie@pagoflex.cl")).thenReturn(Optional.empty());
        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.restablecer(
                new RestablecerRequest("nadie@pagoflex.cl", "123456", NUEVA))));
        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.restablecer(
                new RestablecerRequest("", "", NUEVA))));
    }

    @Test
    void restablecer_exigeClaveSeguraYDistintaALaAnterior() {
        conCodigo("123456", LocalDateTime.now().plusMinutes(5));

        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.restablecer(
                new RestablecerRequest("camila@pagoflex.cl", "123456", "sinmayuscula1#"))));
        ResponseStatusException repetida = assertThrows(ResponseStatusException.class, () -> usuarioService.restablecer(
                new RestablecerRequest("camila@pagoflex.cl", "123456", CLAVE)));
        assertTrue(repetida.getReason().contains("distinta"));
    }

    @Test
    void cambiarContrasena_validaLaActualYLasReglas() {
        Usuario usuario = camila();
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));

        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.cambiarContrasena(1L, new CambiarContrasenaRequest("", NUEVA))));
        assertEquals(HttpStatus.UNAUTHORIZED, estado(() -> usuarioService.cambiarContrasena(1L, new CambiarContrasenaRequest("Otra#2026", NUEVA))));
        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.cambiarContrasena(1L, new CambiarContrasenaRequest(CLAVE, "corta"))));
        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.cambiarContrasena(1L, new CambiarContrasenaRequest(CLAVE, CLAVE))));
        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    @Test
    void cambiarContrasena_correcta_guardaCifradaYQuitaLaObligacion() {
        Usuario usuario = camila();
        usuario.setDebeCambiarContrasena(true);
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));

        usuarioService.cambiarContrasena(1L, new CambiarContrasenaRequest(CLAVE, NUEVA));

        assertTrue(cifrador.matches(NUEVA, usuario.getContrasena()));
        assertFalse(usuario.isDebeCambiarContrasena());
        verify(usuarioRepository).save(usuario);
    }

    @Test
    void actualizarPerfil_comunaMuyLarga_responde400() {
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(camila()));

        assertEquals(HttpStatus.BAD_REQUEST, estado(() -> usuarioService.actualizarPerfil(1L,
                new ActualizarPerfilRequest("Camila Rojas", "camila@pagoflex.cl", null, "x".repeat(61)))));
    }

}
