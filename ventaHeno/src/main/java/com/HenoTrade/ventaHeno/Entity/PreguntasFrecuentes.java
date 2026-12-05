package com.HenoTrade.ventaHeno.Entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "preguntas_frecuentes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PreguntasFrecuentes {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_pregunta", nullable = false, unique = true)
    private Long idPregunta;

    @Column(name = "pregunta", nullable = false, length = 250)
    private String pregunta;

    // Se usa columnDefinition = "TEXT" porque las respuestas agrícolas suelen
    // requerir varios párrafos
    @Column(name = "respuesta", nullable = false, columnDefinition = "TEXT")
    private String respuesta;

    // Compatible con las categorías de tickets: CALIDAD_FORRAJE, LOGISTICA,
    // FACTURACION, GENERAL
    @Column(name = "categoria", nullable = false, length = 50)
    private String categoria;

    @Column(name = "orden", nullable = false)
    @Builder.Default
    private Integer orden = 1;

    @Column(name = "activo", nullable = false)
    @Builder.Default
    private Boolean activo = true;

    @Column(name = "suma_puntuacion")
    @Builder.Default
    private Integer sumaPuntuacion = 0;

    @Column(name = "total_votos")
    @Builder.Default
    private Integer totalVotos = 0;

    @Column(name = "votos_utiles")
    @Builder.Default
    private Integer votosUtiles = 0;

    public Double getPromedioPuntuacion() {
        int votos = totalVotos != null ? totalVotos : 0;
        int suma = sumaPuntuacion != null ? sumaPuntuacion : 0;
        if (votos <= 0) {
            return 0.0;
        }
        return Math.round(((double) suma / votos) * 10.0) / 10.0;
    }

    public Integer getPorcentajeUtilidad() {
        int votos = totalVotos != null ? totalVotos : 0;
        int utiles = votosUtiles != null ? votosUtiles : 0;
        if (votos <= 0) {
            return 0;
        }
        return (int) Math.round(((double) utiles / votos) * 100.0);
    }

}