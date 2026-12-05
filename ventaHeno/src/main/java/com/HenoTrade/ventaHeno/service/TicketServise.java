package com.HenoTrade.ventaHeno.service;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.HenoTrade.ventaHeno.Entity.Cliente;
import com.HenoTrade.ventaHeno.Entity.Factura;
import com.HenoTrade.ventaHeno.Entity.Ticket;
import com.HenoTrade.ventaHeno.Entity.Usuario;
import com.HenoTrade.ventaHeno.Repository.ClienteRepositorio;
import com.HenoTrade.ventaHeno.Repository.FacturaRepositorio;
import com.HenoTrade.ventaHeno.Repository.TicketRepositorio;
import com.HenoTrade.ventaHeno.Repository.UsuarioRepositorio;
import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.transaction.Transactional;

@Service
public class TicketServise {

    @Autowired
    private TicketRepositorio ticketRepositorio;

    @Autowired
    private ClienteRepositorio clienteRepositorio;

    @Autowired
    private FacturaRepositorio facturaRepositorio;

    @Autowired
    private UsuarioRepositorio usuarioRepositorio;

    @Autowired
    private Cloudinary cloudinary;

    @Autowired
    private EmailService emailService;

    @org.springframework.beans.factory.annotation.Value("${agroheno.ticket.dias-max-factura:15}")
    private int diasMaximosFactura;

    @org.springframework.beans.factory.annotation.Value("${agroheno.ticket.dias-max-refutacion:15}")
    private int diasMaximosRefutacion;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper().findAndRegisterModules();

    @Transactional
    public Ticket CrearTicket(String ticketJson, MultipartFile archivoImagen) throws IOException {
        LocalDateTime ahora = LocalDateTime.now();
        // 1. Convertir JSON a objeto Java usando instancia compartida thread-safe
        Ticket ticket = OBJECT_MAPPER.readValue(ticketJson, Ticket.class);

        // 1. Fecha de inicio
        ticket.setFechaInicio(ahora);

        // 2. Estado inicial único permitido al radicar: RADICADO
        ticket.setEstadoTicket("RADICADO");

        // 3. Generar Código de Radicado Único (Ej: TKT-2026-X8F21A)
        if (ticket.getCodigoRadicado() == null || ticket.getCodigoRadicado().trim().isEmpty()) {
            String codigo = "TKT-" + ahora.getYear() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
            ticket.setCodigoRadicado(codigo);
        }

        // 4. Extraer cédula/ID y/o correo de contacto (permite crear ticket con cédula, con correo o ambos, incluso sin cuenta)
        String cedulaIngresada = "";
        if (ticket.getCedulaContacto() != null && !ticket.getCedulaContacto().trim().isEmpty()) {
            cedulaIngresada = ticket.getCedulaContacto().trim();
        } else if (ticket.getCliente() != null && ticket.getCliente().getCedula() != null
                && !ticket.getCliente().getCedula().trim().isEmpty()) {
            cedulaIngresada = ticket.getCliente().getCedula().trim();
        }

        String correoIngresado = "";
        if (ticket.getCorreoContacto() != null && !ticket.getCorreoContacto().trim().isEmpty()) {
            correoIngresado = ticket.getCorreoContacto().trim();
        } else if (ticket.getCliente() != null && ticket.getCliente().getCorreo() != null
                && !ticket.getCliente().getCorreo().trim().isEmpty()) {
            correoIngresado = ticket.getCliente().getCorreo().trim();
        }

        if (cedulaIngresada.isEmpty() && correoIngresado.isEmpty()) {
            throw new IllegalArgumentException("Debes ingresar la cédula/ID o un correo electrónico para radicar el ticket.");
        }

        ticket.setCedulaContacto(cedulaIngresada.isEmpty() ? null : cedulaIngresada);
        ticket.setCorreoContacto(correoIngresado.isEmpty() ? null : correoIngresado);

        // Asociar Cliente registrado si coincide por cédula o por correo (no falla si no tiene cuenta)
        Cliente clienteDb = null;
        if (!cedulaIngresada.isEmpty()) {
            clienteDb = this.clienteRepositorio.findById(cedulaIngresada).orElse(null);
        }
        if (clienteDb == null && !correoIngresado.isEmpty()) {
            clienteDb = this.clienteRepositorio.findFirstByCorreoIgnoreCase(correoIngresado).orElse(null);
        }
        ticket.setCliente(clienteDb);

        if (ticket.getFactura() != null && ticket.getFactura().getIdFactura() != null) {
            Long idFacturaSolicitada = ticket.getFactura().getIdFactura();
            Factura facturaDb = this.facturaRepositorio.findById(idFacturaSolicitada).orElse(null);
            if (facturaDb == null) {
                throw new IllegalArgumentException("No existe ninguna factura registrada con el número #" + idFacturaSolicitada + ".");
            }

            if (facturaDb.getFechaFactura() != null) {
                java.time.LocalDate fechaCompra = facturaDb.getFechaFactura().toLocalDate();
                java.time.LocalDate hoy = ahora.toLocalDate();
                long diasTranscurridos = java.time.temporal.ChronoUnit.DAYS.between(fechaCompra, hoy);
                if (diasTranscurridos > diasMaximosFactura) {
                    throw new IllegalArgumentException("No es posible crear un ticket para la Factura #"
                            + facturaDb.getIdFactura() + " porque fue emitida el " + fechaCompra
                            + " (hace " + diasTranscurridos + " días). Solo se permiten reclamos sobre facturas recientes de máximo "
                            + diasMaximosFactura + " días.");
                }
            }

            ticket.setFactura(facturaDb);

            if (ticket.getCliente() == null && facturaDb != null && facturaDb.getCedulaC() != null) {
                Cliente clienteDeFactura = this.clienteRepositorio.findById(facturaDb.getCedulaC().trim()).orElse(null);
                ticket.setCliente(clienteDeFactura);
            }
            if (ticket.getCorreoContacto() == null && facturaDb != null && facturaDb.getCorreoC() != null
                    && !facturaDb.getCorreoC().trim().isEmpty()) {
                ticket.setCorreoContacto(facturaDb.getCorreoC().trim());
            }
            if (ticket.getCedulaContacto() == null && facturaDb != null && facturaDb.getCedulaC() != null
                    && !facturaDb.getCedulaC().trim().isEmpty()) {
                ticket.setCedulaContacto(facturaDb.getCedulaC().trim());
            }
        }

        if (ticket.getCorreoContacto() == null && ticket.getCliente() != null
                && ticket.getCliente().getCorreo() != null && !ticket.getCliente().getCorreo().trim().isEmpty()) {
            ticket.setCorreoContacto(ticket.getCliente().getCorreo().trim());
        }
        if (ticket.getCedulaContacto() == null && ticket.getCliente() != null
                && ticket.getCliente().getCedula() != null && !ticket.getCliente().getCedula().trim().isEmpty()) {
            ticket.setCedulaContacto(ticket.getCliente().getCedula().trim());
        }

        // 2. Subir el archivo a Cloudinary si viene una imagen
        if (archivoImagen != null && !archivoImagen.isEmpty()) {
            Map uploadResult = cloudinary.uploader().upload(archivoImagen.getBytes(), ObjectUtils.emptyMap());
            String linkImagen = (String) uploadResult.get("secure_url");
            ticket.setEvidenciaImg(linkImagen);
        }

        // 5. MOTOR DE CÁLCULO: Calcular puntaje automático y recomendar prioridad + SLA
        calcularPuntajeYPrioridadRecomendada(ticket, ahora);

        // 6. Valores que inician nulos en la creación
        ticket.setFechaFin(null);
        ticket.setRespuesta(null);
        ticket.setTecnicoAsignado(null);

        // 7. Guardar ticket
        Ticket ticketGuardado = this.ticketRepositorio.save(ticket);

        // 8. Enviar correo de confirmación de radicado (al correo ingresado o al del cliente registrado)
        try {
            String correoDestino = obtenerCorreoNotificacion(ticketGuardado);
            if (correoDestino != null && !correoDestino.isEmpty()) {
                this.emailService.enviarNotificacionTicketRadicado(
                        ticketGuardado,
                        correoDestino,
                        obtenerNombreNotificacion(ticketGuardado));
            }
        } catch (Exception e) {
            System.err.println("Aviso: No se pudo despachar el correo de notificación del ticket: " + e.getMessage());
        }

        return ticketGuardado;
    }

    /**
     * Motor de priorización inteligente:
     * Evalúa la categoría, urgencia en el texto, monto económico y evidencias,
     * calcula un puntaje (0 - 100) y recomienda la prioridad y fecha límite de SLA.
     */
    private void calcularPuntajeYPrioridadRecomendada(Ticket ticket, LocalDateTime ahora) {
        int puntaje = 0;

        // Factores 1: Impacto según la Categoría del problema
        String categoria = ticket.getCategoriaTicket() != null ? ticket.getCategoriaTicket().toUpperCase() : "";
        switch (categoria) {
            case "CALIDAD_FORRAJE":
            case "PRODUCTO_DANADO":
                // Riesgo directo para la salud del ganado (urgencia máxima)
                puntaje += 40;
                break;
            case "LOGISTICA":
            case "ENTREGA":
                // Retraso de despacho / camión no llega
                puntaje += 30;
                break;
            case "FACTURACION":
            case "PAGO":
                // Discrepancia en cobro
                puntaje += 20;
                break;
            case "SOPORTE_WEB":
            case "APP":
            default:
                puntaje += 10;
                break;
        }

        // Factores 2: Detección de palabras de emergencia en título o descripción
        String texto = ((ticket.getTituloTicket() != null ? ticket.getTituloTicket() : "") + " " +
                (ticket.getDescripcionTicket() != null ? ticket.getDescripcionTicket() : "")).toLowerCase();

        if (texto.contains("hongo") || texto.contains("moho") || texto.contains("podrido") ||
                texto.contains("intoxic") || texto.contains("enfermo") || texto.contains("urgente") ||
                texto.contains("inmediato") || texto.contains("grave")) {
            puntaje += 25; // Suma puntos por criticidad evidente
        }

        // Factores 3: Impacto Económico (si viene de una compra importante)
        if (ticket.getFactura() != null && ticket.getFactura().getTotalVenta() != null) {
            double totalCompra = ticket.getFactura().getTotalVenta();
            if (totalCompra >= 1000000) {
                puntaje += 20; // Compra grande / cliente mayorista
            } else if (totalCompra >= 300000) {
                puntaje += 10;
            }
        }

        // Factores 4: Evidencia fotográfica adjunta
        if (ticket.getEvidenciaImg() != null && !ticket.getEvidenciaImg().trim().isEmpty()) {
            puntaje += 15; // Reclamo sustentado con prueba gráfica
        }

        // Limitar puntaje entre 10 y 100
        puntaje = Math.min(100, Math.max(10, puntaje));
        ticket.setPuntajePrioridad(puntaje);

        // DETERMINAR LA PRIORIDAD RECOMENDADA Y EL SLA SEGÚN EL PUNTAJE CALCULADO:
        String prioridadRecomendada;
        long horasSla;

        if (puntaje >= 75) {
            prioridadRecomendada = "CRITICA";
            horasSla = 24; // 1 día máximo para resolver
        } else if (puntaje >= 50) {
            prioridadRecomendada = "ALTA";
            horasSla = 48; // 2 días
        } else if (puntaje >= 30) {
            prioridadRecomendada = "MEDIA";
            horasSla = 96; // 4 días
        } else {
            prioridadRecomendada = "BAJA";
            horasSla = 168; // 7 días
        }

        ticket.setPrioridad(prioridadRecomendada);
        ticket.setFechaLimite(ahora.plusHours(horasSla));
        ticket.setSlaVencido(false);
    }

    // Listar todos los tickets (ordenados de forma ascendente por fecha límite para
    // priorizar los más próximos a vencerse)
    public List<Ticket> buscarTodos() {
        return this.ticketRepositorio.findAll(org.springframework.data.domain.Sort
                .by(org.springframework.data.domain.Sort.Direction.ASC, "fechaLimite")
                .and(org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC,
                        "idTicket")));
    }

    // Filtrar tickets en la base de datos (PostgreSQL) por estado, prioridad,
    // categoría y búsqueda textual
    public List<Ticket> filtrarTickets(String estado, String prioridad, String categoria, String busqueda) {
        String Estado = (estado != null && !estado.trim().isEmpty() && !estado.equalsIgnoreCase("TODOS"))
                ? estado.trim()
                : null;
        String Prioridad = (prioridad != null && !prioridad.trim().isEmpty() && !prioridad.equalsIgnoreCase("TODAS"))
                ? prioridad.trim()
                : null;
        String Categoria = (categoria != null && !categoria.trim().isEmpty() && !categoria.equalsIgnoreCase("TODAS"))
                ? categoria.trim()
                : null;
        String Busqueda = (busqueda != null && !busqueda.trim().isEmpty()) ? busqueda.trim() : null;

        return this.ticketRepositorio.filtrarTickets(Estado, Prioridad, Categoria, Busqueda);
    }

    // Listar tickets de un cliente
    public List<Ticket> buscarPorCliente(String cedula) {
        if (cedula == null || cedula.trim().isEmpty()) {
            return List.of();
        }
        return this.ticketRepositorio.buscarPorCedulaCliente(cedula.trim());
    }

    public List<Ticket> buscarPorAsesor(String cedula) {
        return buscarPorAsesor(cedula, null);
    }

    public List<Ticket> buscarPorAsesor(String cedula, String busqueda) {
        if (cedula == null || cedula.trim().isEmpty()) {
            return List.of();
        }
        try {
            Long cedulaLong = Long.parseLong(cedula.trim());
            if (busqueda != null && !busqueda.trim().isEmpty()) {
                return this.ticketRepositorio.buscarPorAsesorYFiltro(cedulaLong, busqueda.trim());
            }
            return this.ticketRepositorio.buscarPorCedulaAsesor(cedulaLong);
        } catch (NumberFormatException e) {
            return List.of();
        }
    }

    public List<Ticket> buscarAtendidosPorAsesor(String cedula, Integer anio, Integer mes, Integer dia) {
        if (cedula == null || cedula.trim().isEmpty()) {
            return List.of();
        }
        try {
            Long cedulaLong = Long.parseLong(cedula.trim());
            return this.ticketRepositorio.buscarAtendidosPorAsesorYFecha(cedulaLong, anio, mes, dia);
        } catch (NumberFormatException e) {
            return List.of();
        }
    }

    public List<Ticket> buscarPorAsesorYEstado(String cedula) {
        if (cedula == null || cedula.trim().isEmpty()) {
            return List.of();
        }
        try {
            Long cedulaLong = Long.parseLong(cedula.trim());
            return this.ticketRepositorio.buscarPorCedulaAsesorYestado(cedulaLong);
        } catch (NumberFormatException e) {
            return List.of();
        }
    }

    // Listar tickets de una factura
    public List<Ticket> buscarPorFactura(Long idFactura) {
        return this.ticketRepositorio.findByFacturaIdFactura(idFactura);
    }

    // Listar exclusivamente usuarios con rol asesor
    public List<Usuario> listarAsesores() {
        List<Usuario> lista = this.usuarioRepositorio.findAsesores();
        // Ocultar contraseñas antes de serializar
        lista.forEach(u -> u.setClave(null));
        return lista;
    }

    // Asignar técnico al ticket
    @Transactional
    public Ticket asignarTecnico(Long idTicket, Long cedulaTecnico) {
        Ticket ticket = this.ticketRepositorio.findById(idTicket)
                .orElseThrow(() -> new RuntimeException("Ticket no encontrado con id: " + idTicket));

        Usuario tecnico = this.usuarioRepositorio.findById(cedulaTecnico)
                .orElseThrow(() -> new RuntimeException("Técnico no encontrado con cédula: " + cedulaTecnico));

        if (tecnico.getActivo() != null && !tecnico.getActivo()) {
            throw new IllegalStateException("El asesor seleccionado (" + tecnico.getNombre()
                    + ") se encuentra inactivo y no puede ser asignado.");
        }

        ticket.setTecnicoAsignado(tecnico);
        ticket.setEstadoTicket("EN_ANALISIS");
        Ticket ticketGuardado = this.ticketRepositorio.save(ticket);

        // Enviar correo de notificación al cliente o correo de contacto con los datos del asesor asignado
        try {
            String correoDestino = obtenerCorreoNotificacion(ticketGuardado);
            if (correoDestino != null && !correoDestino.isEmpty()) {
                this.emailService.enviarNotificacionAsesorAsignado(
                        ticketGuardado,
                        tecnico,
                        correoDestino,
                        obtenerNombreNotificacion(ticketGuardado));
            }
        } catch (Exception e) {
            System.err.println("Aviso: No se pudo despachar el correo de asignación de asesor: " + e.getMessage());
        }

        return ticketGuardado;
    }

    // Dar solución y cerrar ticket
    @Transactional
    public Ticket resolverTicket(Long idTicket, String respuesta) {
        Ticket ticket = this.ticketRepositorio.findById(idTicket)
                .orElseThrow(() -> new RuntimeException("Ticket no encontrado con id: " + idTicket));

        LocalDateTime ahora = LocalDateTime.now();
        ticket.setRespuesta(respuesta);
        ticket.setFechaFin(ahora);
        ticket.setEstadoTicket("RESUELTO");

        if (ticket.getFechaLimite() != null) {
            ticket.setSlaVencido(ahora.isAfter(ticket.getFechaLimite()));
        }
        Ticket ticketGuardado = this.ticketRepositorio.save(ticket);

        // Enviar correo de notificación al cliente o correo de contacto informando la solución del ticket
        try {
            String correoDestino = obtenerCorreoNotificacion(ticketGuardado);
            if (correoDestino != null && !correoDestino.isEmpty()) {
                this.emailService.enviarNotificacionTicketResuelto(
                        ticketGuardado,
                        respuesta,
                        correoDestino,
                        obtenerNombreNotificacion(ticketGuardado));
            }
        } catch (Exception e) {
            System.err.println("Aviso: No se pudo despachar el correo de solución del ticket: " + e.getMessage());
        }

        return ticketGuardado;
    }

    // Refutar por única vez un ticket en estado RESUELTO cuando el cliente considera que no responde a su caso
    @Transactional
    public Ticket refutarTicket(Long idTicket, String motivo) {
        if (motivo == null || motivo.trim().isEmpty()) {
            throw new IllegalArgumentException("Por favor explica el motivo por el cual consideras que la solución no responde a tu caso.");
        }

        Ticket ticket = this.ticketRepositorio.findById(idTicket)
                .orElseThrow(() -> new RuntimeException("Ticket no encontrado con id: " + idTicket));

        if (!"RESUELTO".equalsIgnoreCase(ticket.getEstadoTicket())) {
            throw new IllegalStateException("Solo se puede refutar un ticket que se encuentre en estado RESUELTO.");
        }

        if (Boolean.TRUE.equals(ticket.getRefutado())) {
            throw new IllegalStateException("Este ticket ya fue refutado anteriormente. Solo se permite refutar un ticket una única vez.");
        }

        LocalDateTime ahora = LocalDateTime.now();
        LocalDateTime fechaResolucion = ticket.getFechaFin() != null
                ? ticket.getFechaFin()
                : (ticket.getFechaActualizacion() != null ? ticket.getFechaActualizacion() : ticket.getFechaInicio());
        if (fechaResolucion != null) {
            long diasDesdeResolucion = java.time.temporal.ChronoUnit.DAYS.between(fechaResolucion.toLocalDate(), ahora.toLocalDate());
            if (diasDesdeResolucion > diasMaximosRefutacion) {
                throw new IllegalStateException("El plazo para refutar este ticket venció: fue resuelto hace "
                        + diasDesdeResolucion + " días (máximo permitido: " + diasMaximosRefutacion + " días desde su resolución).");
            }
        }
        ticket.setRespuestaAnterior(ticket.getRespuesta());
        ticket.setRefutado(true);
        ticket.setMotivoRefutacion(motivo.trim());
        ticket.setFechaRefutacion(ahora);
        ticket.setRespuesta(null);
        ticket.setFechaFin(null);

        // Si ya tenía un asesor activo asignado, regresa directamente a EN_ANALISIS en su bandeja
        boolean tieneAsesorActivo = ticket.getTecnicoAsignado() != null
                && (ticket.getTecnicoAsignado().getActivo() == null || ticket.getTecnicoAsignado().getActivo());
        ticket.setEstadoTicket(tieneAsesorActivo ? "EN_ANALISIS" : "RADICADO");

        // Renovar ventana SLA acorde a su prioridad para atender la refutación
        long horasSla;
        String prio = ticket.getPrioridad() != null ? ticket.getPrioridad().trim().toUpperCase() : "MEDIA";
        switch (prio) {
            case "CRITICA":
                horasSla = 24;
                break;
            case "ALTA":
                horasSla = 48;
                break;
            case "BAJA":
                horasSla = 168;
                break;
            case "MEDIA":
            default:
                horasSla = 96;
                break;
        }
        ticket.setFechaLimite(ahora.plusHours(horasSla));
        ticket.setSlaVencido(false);

        return this.ticketRepositorio.save(ticket);
    }

    private String obtenerCorreoNotificacion(Ticket ticket) {
        if (ticket == null)
            return null;
        if (ticket.getCorreoContacto() != null && !ticket.getCorreoContacto().trim().isEmpty()) {
            return ticket.getCorreoContacto().trim();
        }
        if (ticket.getCliente() != null && ticket.getCliente().getCorreo() != null
                && !ticket.getCliente().getCorreo().trim().isEmpty()) {
            return ticket.getCliente().getCorreo().trim();
        }
        if (ticket.getFactura() != null && ticket.getFactura().getCorreoC() != null
                && !ticket.getFactura().getCorreoC().trim().isEmpty()) {
            return ticket.getFactura().getCorreoC().trim();
        }
        return null;
    }

    private String obtenerNombreNotificacion(Ticket ticket) {
        if (ticket == null)
            return "Estimado/a usuario";
        if (ticket.getCliente() != null && ticket.getCliente().getNombre() != null
                && !ticket.getCliente().getNombre().trim().isEmpty()) {
            return ticket.getCliente().getNombre().trim();
        }
        if (ticket.getFactura() != null && ticket.getFactura().getNombreC() != null
                && !ticket.getFactura().getNombreC().trim().isEmpty()) {
            return ticket.getFactura().getNombreC().trim();
        }
        return "Estimado/a usuario";
    }

    // Actualizar manualmente la prioridad del ticket y recalcular su fecha límite
    // SLA
    @Transactional
    public Ticket actualizarPrioridad(Long idTicket, String nuevaPrioridad) {
        if (nuevaPrioridad == null || nuevaPrioridad.trim().isEmpty()) {
            throw new IllegalArgumentException("Debe indicar una prioridad válida.");
        }

        Ticket ticket = this.ticketRepositorio.findById(idTicket)
                .orElseThrow(() -> new RuntimeException("Ticket no encontrado con id: " + idTicket));

        String prioridadNormalizada = nuevaPrioridad.trim().toUpperCase();
        long horasSla;
        switch (prioridadNormalizada) {
            case "CRITICA":
                horasSla = 24;
                break;
            case "ALTA":
                horasSla = 48;
                break;
            case "MEDIA":
                horasSla = 96;
                break;
            case "BAJA":
                horasSla = 168;
                break;
            default:
                throw new IllegalArgumentException(
                        "Prioridad no válida: " + nuevaPrioridad + ". Valores permitidos: CRITICA, ALTA, MEDIA, BAJA.");
        }

        LocalDateTime fechaBase = ticket.getFechaInicio() != null ? ticket.getFechaInicio() : LocalDateTime.now();
        LocalDateTime nuevaFechaLimite = fechaBase.plusHours(horasSla);

        ticket.setPrioridad(prioridadNormalizada);
        ticket.setFechaLimite(nuevaFechaLimite);
        if ("RESUELTO".equalsIgnoreCase(ticket.getEstadoTicket()) && ticket.getFechaFin() != null) {
            ticket.setSlaVencido(ticket.getFechaFin().isAfter(nuevaFechaLimite));
        } else {
            ticket.setSlaVencido(LocalDateTime.now().isAfter(nuevaFechaLimite));
        }

        return this.ticketRepositorio.save(ticket);
    }

    public List<Ticket> buscarPorCedulaClienteYEstado(String cedula, String estado) {
        return buscarPorCedulaClienteYEstado(cedula, estado, null);
    }

    public List<Ticket> buscarPorCedulaClienteYEstado(String cedula, String estado, String categoria) {
        if (cedula == null || cedula.trim().isEmpty()) {
            return List.of();
        }
        String estadoLimpio = (estado != null && !estado.trim().isEmpty()) ? estado.trim() : null;
        String categoriaLimpia = (categoria != null && !categoria.trim().isEmpty()) ? categoria.trim() : null;
        return this.ticketRepositorio.buscarPorCedulaClienteYEstado(cedula.trim(), estadoLimpio, categoriaLimpia);
    }

}
