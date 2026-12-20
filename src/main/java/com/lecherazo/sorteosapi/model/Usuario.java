package com.lecherazo.sorteosapi.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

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

    @OneToMany(mappedBy = "usuario")
    private List<Boleto> boletos;

    public enum Rol {
        ADMIN, CLIENTE
    }
}
