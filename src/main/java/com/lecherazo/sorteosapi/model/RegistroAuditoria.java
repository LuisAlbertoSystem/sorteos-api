package com.lecherazo.sorteosapi.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Quién hizo qué acción sensible y cuándo (pagos, sorteos, devoluciones). */
@Entity
@Table(name = "auditoria")
@Getter
@Setter
@NoArgsConstructor
public class RegistroAuditoria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private LocalDateTime fecha;
    private String correo;
    private String accion;
    @Column(length = 500)
    private String detalle;
}
