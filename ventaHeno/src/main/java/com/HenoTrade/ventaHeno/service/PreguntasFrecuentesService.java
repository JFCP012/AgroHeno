package com.HenoTrade.ventaHeno.service;

import org.springframework.stereotype.Service;
import com.HenoTrade.ventaHeno.Entity.PreguntasFrecuentes;
import com.HenoTrade.ventaHeno.Repository.PreguntasFrecuentesRepositorio;
import java.util.List;

@Service
public class PreguntasFrecuentesService {

    private final PreguntasFrecuentesRepositorio preguntasFrecuentesRepositorio;

    public PreguntasFrecuentesService(PreguntasFrecuentesRepositorio preguntasFrecuentesRepositorio) {
        this.preguntasFrecuentesRepositorio = preguntasFrecuentesRepositorio;
    }

    public PreguntasFrecuentes crearPreguntasFrecuentes(PreguntasFrecuentes preguntasFrecuentes) {
        if ("GENERAL".equalsIgnoreCase(preguntasFrecuentes.getCategoria())) {
            preguntasFrecuentes.setCategoria("SOPORTE_WEB");
        }
        return this.preguntasFrecuentesRepositorio.save(preguntasFrecuentes);
    }

    public PreguntasFrecuentes buscarPorId(Long id) {
        return this.preguntasFrecuentesRepositorio.findById(id).orElse(null);
    }

    public PreguntasFrecuentes desactivar(Long id) {
        PreguntasFrecuentes preguntasFrecuentes = preguntasFrecuentesRepositorio.findById(id).orElse(null);
        if (preguntasFrecuentes != null) {
            preguntasFrecuentes.setActivo(false);
            return this.preguntasFrecuentesRepositorio.save(preguntasFrecuentes);
        }
        return null;
    }

    public PreguntasFrecuentes editar(Long id, PreguntasFrecuentes datosActualizados) {
        PreguntasFrecuentes existente = this.preguntasFrecuentesRepositorio.findById(id).orElse(null);
        if (existente != null && datosActualizados != null) {
            existente.setPregunta(datosActualizados.getPregunta());
            existente.setRespuesta(datosActualizados.getRespuesta());
            String cat = datosActualizados.getCategoria();
            if ("GENERAL".equalsIgnoreCase(cat)) {
                cat = "SOPORTE_WEB";
            }
            existente.setCategoria(cat);
            if (datosActualizados.getOrden() != null) {
                existente.setOrden(datosActualizados.getOrden());
            }
            if (datosActualizados.getActivo() != null) {
                existente.setActivo(datosActualizados.getActivo());
            }
            return this.preguntasFrecuentesRepositorio.save(existente);
        }
        return null;
    }

    public List<PreguntasFrecuentes> buscarTodos() {
        return this.preguntasFrecuentesRepositorio.findAll();
    }

    public List<PreguntasFrecuentes> buscarPorFiltros(String categoria, Boolean activo) {
        return this.preguntasFrecuentesRepositorio.buscarPorFiltros(categoria, activo);
    }

    public List<PreguntasFrecuentes> buscarPorCategoria(String categoria) {
        return this.buscarPorFiltros(categoria, null);
    }

    public List<PreguntasFrecuentes> buscarPorEstado(Boolean activo) {
        return this.buscarPorFiltros(null, activo);
    }

    @org.springframework.transaction.annotation.Transactional
    public PreguntasFrecuentes calificar(Long id, Integer puntuacion, Integer puntuacionAnterior) {
        if (puntuacion == null || puntuacion < 1 || puntuacion > 5) {
            throw new IllegalArgumentException("La puntuación debe estar entre 1 y 5 estrellas.");
        }
        PreguntasFrecuentes faq = this.preguntasFrecuentesRepositorio.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("No se encontró la pregunta frecuente con id: " + id));

        int sumaActual = faq.getSumaPuntuacion() != null ? faq.getSumaPuntuacion() : 0;
        int votosActuales = faq.getTotalVotos() != null ? faq.getTotalVotos() : 0;
        int utilesActuales = faq.getVotosUtiles() != null ? faq.getVotosUtiles() : 0;

        if (puntuacionAnterior != null && puntuacionAnterior >= 1 && puntuacionAnterior <= 5 && votosActuales > 0) {
            // El usuario está actualizando su calificación previa sin duplicar el conteo de votos
            sumaActual = Math.max(0, sumaActual - puntuacionAnterior) + puntuacion;
            if (puntuacionAnterior >= 4 && puntuacion < 4) {
                utilesActuales = Math.max(0, utilesActuales - 1);
            } else if (puntuacionAnterior < 4 && puntuacion >= 4) {
                utilesActuales = Math.min(votosActuales, utilesActuales + 1);
            }
        } else {
            votosActuales += 1;
            sumaActual += puntuacion;
            if (puntuacion >= 4) {
                utilesActuales += 1;
            }
        }

        faq.setTotalVotos(votosActuales);
        faq.setSumaPuntuacion(sumaActual);
        faq.setVotosUtiles(utilesActuales);

        return this.preguntasFrecuentesRepositorio.save(faq);
    }

}
