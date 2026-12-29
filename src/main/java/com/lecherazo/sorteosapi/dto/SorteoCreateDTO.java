package com.lecherazo.sorteosapi.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class SorteoCreateDTO {

    @NotBlank(message = "El título es obligatorio")
    @Size(max = 255, message = "El título no puede pasar de 255 caracteres")
    private String titulo;

    @Size(max = 4000, message = "La descripción no puede pasar de 4000 caracteres")
    private String descripcion;

    @Size(max = 255, message = "El premio no puede pasar de 255 caracteres")
    private String premio;

    @Size(max = 10000, message = "Las bases no pueden pasar de 10000 caracteres")
    private String bases;

    @NotNull(message = "El total de números es obligatorio")
    @Min(value = 1, message = "El total de números debe ser mayor a 0")
    @Max(value = 100000, message = "El total de números no puede pasar de 100000")
    private Integer totalNumeros;

    @NotNull(message = "El precio por número es obligatorio")
    @DecimalMin(value = "0", message = "El precio no puede ser negativo")
    @Digits(integer = 8, fraction = 2, message = "El precio admite hasta 2 decimales")
    private BigDecimal precioPorNumero;

    @Min(value = 1, message = "El máximo por persona debe estar entre 1 y 100")
    @Max(value = 100, message = "El máximo por persona debe estar entre 1 y 100")
    private Integer maxPorPersona;

    private LocalDateTime fechaSorteo;

    /** CLASICO (un ganador, por defecto) o LLUVIA (varios ganadores y suplentes, en vivo). */
    @Pattern(regexp = "CLASICO|LLUVIA", message = "La modalidad debe ser CLASICO o LLUVIA")
    private String modalidad;

    @Min(value = 1, message = "Los premios deben estar entre 1 y 20")
    @Max(value = 20, message = "Los premios deben estar entre 1 y 20")
    private Integer cantidadGanadores;

    @Min(value = 0, message = "Los suplentes deben estar entre 0 y 10")
    @Max(value = 10, message = "Los suplentes deben estar entre 0 y 10")
    private Integer suplentes;

    /** La Yapa: premios sorpresa entre quienes no salieron, revelados al final (solo Lluvia). */
    @Min(value = 0, message = "La Yapa debe estar entre 0 y 3")
    @Max(value = 3, message = "La Yapa debe estar entre 0 y 3")
    private Integer yapas;

    @Size(max = 200, message = "El premio de la Yapa admite hasta 200 caracteres")
    private String premioYapa;

    /** Cofre: el nombre del premio de cada puesto, en orden (1.º, 2.º...). */
    @Size(max = 20, message = "El cofre admite hasta 20 premios")
    private java.util.List<@Size(max = 120, message = "Cada premio del cofre admite hasta 120 caracteres") String> premiosPuestos;

    /** PAGADO (por defecto) o GRATIS: se entra con un alias, sin pagar, un número por persona. */
    @Pattern(regexp = "PAGADO|GRATIS", message = "El acceso debe ser PAGADO o GRATIS")
    private String acceso;
}
