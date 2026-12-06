package cl.duocuc.usuarios;

import cl.duocuc.usuarios.config.DatosIniciales;
import cl.duocuc.usuarios.model.Rol;
import cl.duocuc.usuarios.model.Usuario;
import cl.duocuc.usuarios.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DatosInicialesTest {

    @Mock
    private UsuarioRepository usuarioRepository;

    private final PasswordEncoder cifrador = new BCryptPasswordEncoder(4);

    private DatosIniciales datosIniciales;

    @BeforeEach
    void preparar() {
        datosIniciales = new DatosIniciales(usuarioRepository, cifrador);
    }

    @Test
    @SuppressWarnings("unchecked")
    void run_conBaseVacia_cargaLasCuentasConClaveCifradaYElAdministrador() {
        when(usuarioRepository.count()).thenReturn(0L);
        when(usuarioRepository.findByCorreoIgnoreCase("admin@pagoflex.cl")).thenReturn(Optional.empty());
        when(usuarioRepository.findAll()).thenReturn(List.of());
        ArgumentCaptor<List<Usuario>> captor = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<Usuario> admin = ArgumentCaptor.forClass(Usuario.class);

        datosIniciales.run();

        verify(usuarioRepository, times(2)).saveAll(captor.capture());
        List<Usuario> usuarios = captor.getAllValues().get(0);
        assertEquals(20, usuarios.size());
        assertEquals(8, usuarios.stream().filter(u -> u.getRol() == Rol.USUARIO_FINAL).count());
        assertTrue(cifrador.matches("PagoFlex#2026", usuarios.get(0).getContrasena()));
        verify(usuarioRepository).save(admin.capture());
        assertEquals(Rol.ADMINISTRADOR, admin.getValue().getRol());
    }

    @Test
    @SuppressWarnings("unchecked")
    void run_conDatosAntiguos_cifraLasClavesEnTextoPlano() {
        Usuario antiguo = Usuario.builder().id(1L).nombre("Camila Rojas").contrasena("123456").rol(Rol.USUARIO_FINAL).build();
        Usuario cifrado = Usuario.builder().id(2L).nombre("Luis Muñoz").contrasena(cifrador.encode("x")).rol(Rol.USUARIO_FINAL).build();
        when(usuarioRepository.count()).thenReturn(20L);
        when(usuarioRepository.findByCorreoIgnoreCase("admin@pagoflex.cl")).thenReturn(Optional.of(new Usuario()));
        when(usuarioRepository.findAll()).thenReturn(List.of(antiguo, cifrado));
        ArgumentCaptor<List<Usuario>> captor = ArgumentCaptor.forClass(List.class);

        datosIniciales.run();

        verify(usuarioRepository).saveAll(captor.capture());
        assertEquals(List.of(antiguo), captor.getValue());
        assertTrue(cifrador.matches("PagoFlex#2026", antiguo.getContrasena()));
        verify(usuarioRepository, never()).save(any(Usuario.class));
    }
}
