package cl.duocuc.usuarios.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.ColumnDefault;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "usuarios")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(nullable = false, unique = true, length = 12)
    private String rut;

    @Column(nullable = false, unique = true, length = 100)
    private String correo;

    @Column(length = 100)
    private String contrasena;

    @Column(length = 20)
    private String telefono;

    @Column(length = 60)
    private String comuna;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Rol rol;

    @Column(name = "empresa_id")
    private Long empresaId;

    @Column(length = 60)
    private String cargo;

    @Column(length = 100)
    private String avatar;

    @Column(name = "codigo_recuperacion", length = 6)
    private String codigoRecuperacion;

    @Column(name = "vencimiento_codigo")
    private LocalDateTime vencimientoCodigo;

    @Column(name = "intentos_codigo", nullable = false)
    @ColumnDefault("0")
    private int intentosCodigo;

    @Column(name = "debe_cambiar_contrasena", nullable = false)
    @ColumnDefault("0")
    private boolean debeCambiarContrasena;

    @Builder.Default
    @Column(nullable = false)
    @ColumnDefault("1")
    private boolean activo = true;

    @Column(name = "intentos_fallidos", nullable = false)
    @ColumnDefault("0")
    private int intentosFallidos;

    @Column(name = "bloqueado_hasta")
    private LocalDateTime bloqueadoHasta;
}
