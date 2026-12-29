package com.lecherazo.sorteosapi.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "usuarios")
@Getter
@Setter
@NoArgsConstructor
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String nombre;

    /** Siempre en minúsculas y sin espacios en los extremos. */
    @Column(nullable = false, unique = true)
    private String correo;

    private String telefono;

    @Column(nullable = false)
    private String password;

    @Enumerated(EnumType.STRING)
    private Rol rol;

    private String codigoRecuperacion;
    private LocalDateTime codigoRecuperacionExpira;
    private Integer intentosRecuperacion;

    /** Cambia al cambiar o recuperar la contraseña: invalida los tokens anteriores. */
    @Column(nullable = false)
    private int tokenVersion = 0;

    private LocalDateTime terminosAceptadosEn;

    public enum Rol {
        ADMIN, CLIENTE
    }
}
