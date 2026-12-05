import { Component, OnInit, inject, ChangeDetectorRef } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, ActivatedRoute } from '@angular/router';
import { Ticket, CategoriaTicket } from '../../models/ticket';
import { Cliente } from '../../models/Cliente';
import { TicketService } from '../../services/ticket.service';

@Component({
  selector: 'app-crear-ticket',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './crearTicket.html',
  styleUrls: ['./crearTicket.css']
})
export class CrearTicketComponent implements OnInit {
  private router = inject(Router);
  private route = inject(ActivatedRoute);
  private ticketService = inject(TicketService);
  private cdr = inject(ChangeDetectorRef);

  cliente: Cliente | null = null;

  // Opciones del menú desplegable de cédula (a elección del usuario, sin autocompletar forzado)
  opcionesCedula: { cedula: string; nombre: string; subtitulo: string; correo?: string }[] = [];
  menuCedulaAbierto: boolean = false;
  private blurTimer: any = null;

  // Formulario
  ticket: Ticket = {
    tituloTicket: '',
    descripcionTicket: '',
    categoriaTicket: 'CALIDAD_FORRAJE'
  };

  cedulaClienteInput: string = '';
  correoClienteInput: string = '';
  idFacturaInput: number | null = null;

  // Archivo de Evidencia
  archivoImagen: File | null = null;
  previewImagenUrl: string | null = null;

  // Estados de interfaz
  enviando: boolean = false;
  errorMensaje: string | null = null;
  ticketExitoso: Ticket | null = null;
  copiado: boolean = false;

  categorias: { id: CategoriaTicket; nombre: string; desc: string; icon: string }[] = [
    {
      id: 'CALIDAD_FORRAJE',
      nombre: 'Calidad del Forraje',
      desc: 'Hongo, moho, pasto húmedo, olor fuerte o forraje dañado',
      icon: '🌿'
    },
    {
      id: 'LOGISTICA',
      nombre: 'Logística y Entrega',
      desc: 'Retraso de despacho, camión no llegó o pedido incompleto',
      icon: '🚚'
    },
    {
      id: 'FACTURACION',
      nombre: 'Facturación y Cobro',
      desc: 'Discrepancia en valor facturado, recibo o comprobante',
      icon: '📄'
    },
    {
      id: 'SOPORTE_WEB',
      nombre: 'Soporte de Plataforma',
      desc: 'Problemas con tu cuenta, login o acceso a la tienda web',
      icon: '💻'
    }
  ];

  ngOnInit(): void {
    // 1. Cargar cliente o usuario interno logueado para ofrecer su cédula en el menú desplegable (sin forzar ni bloquear el campo)
    const guardado = localStorage.getItem('clienteActivo');
    if (guardado) {
      try {
        this.cliente = JSON.parse(guardado);
        if (this.cliente?.cedula) {
          this.opcionesCedula.push({
            cedula: String(this.cliente.cedula),
            nombre: this.cliente.nombre || 'Cliente activo',
            subtitulo: 'Mi cédula',
            correo: this.cliente.correo || ''
          });
        }
      } catch {
        this.cliente = null;
      }
    }

    const usuarioInternoRaw = sessionStorage.getItem('usuario');
    if (usuarioInternoRaw) {
      try {
        const uInterno = JSON.parse(usuarioInternoRaw);
        if (uInterno?.cedulaU && !this.opcionesCedula.some(o => o.cedula === String(uInterno.cedulaU))) {
          this.opcionesCedula.push({
            cedula: String(uInterno.cedulaU),
            nombre: uInterno.nombre || 'Usuario interno',
            subtitulo: 'Mi ID'
          });
        }
      } catch {
        // Ignorar si no hay sesión interna válida
      }
    }

    // 2. Pre-llenar datos únicamente cuando el ticket viene asociado a una factura específica
    const paramFactura = this.route.snapshot.queryParamMap.get('idFactura');
    const tieneFacturaAsociada = !!(paramFactura && !isNaN(Number(paramFactura)));
    const paramCedula = this.route.snapshot.queryParamMap.get('cedula') || this.route.snapshot.queryParamMap.get('cedulaU');

    if (paramCedula && !this.opcionesCedula.some(o => o.cedula === paramCedula)) {
      this.opcionesCedula.push({
        cedula: paramCedula,
        nombre: this.cliente?.nombre || 'Cliente',
        subtitulo: 'Mi cédula',
        correo: this.cliente?.correo || ''
      });
    }

    if (tieneFacturaAsociada) {
      this.idFacturaInput = Number(paramFactura);
      this.cedulaClienteInput = paramCedula || (this.cliente?.cedula ? String(this.cliente.cedula) : '');
      if (this.cliente?.correo) {
        this.correoClienteInput = this.cliente.correo;
      }

      const paramHeno = this.route.snapshot.queryParamMap.get('heno') || this.route.snapshot.queryParamMap.get('tipoHeno');
      if (paramHeno) {
        this.ticket.tituloTicket = `Inconveniente con ${paramHeno} (Factura #${paramFactura})`;
        this.ticket.descripcionTicket = `Reporto un inconveniente con el producto ${paramHeno} adquirido en la Factura #${paramFactura}: `;
        this.ticket.categoriaTicket = 'CALIDAD_FORRAJE';
      } else {
        this.ticket.tituloTicket = `Inconveniente con Factura #${paramFactura}`;
        this.ticket.descripcionTicket = `Reporto un inconveniente con el pedido de la Factura #${paramFactura}: `;
      }
    } else {
      // Sin factura asociada: de entrada no muestra nada prellenado; la cédula solo se elige desde el menú desplegable
      this.cedulaClienteInput = '';
      this.correoClienteInput = '';
    }
  }

    abrirMenuCedula(): void {
      if(this.blurTimer) {
      clearTimeout(this.blurTimer);
      this.blurTimer = null;
    }
    if (this.opcionesCedula.length > 0) {
      this.menuCedulaAbierto = true;
    }
  }

  toggleMenuCedula(): void {
    if (this.opcionesCedula.length === 0) return;
    this.menuCedulaAbierto = !this.menuCedulaAbierto;
  }

  onCedulaFocusOut(): void {
    this.blurTimer = setTimeout(() => {
      this.menuCedulaAbierto = false;
      this.cdr.detectChanges();
    }, 150);
  }

  seleccionarOpcionCedula(op: { cedula: string; nombre: string; subtitulo: string; correo?: string }): void {
    this.cedulaClienteInput = op.cedula;
    if (!this.correoClienteInput?.trim() && op.correo) {
      this.correoClienteInput = op.correo;
    }
    this.menuCedulaAbierto = false;
    this.cdr.detectChanges();
  }

  limpiarCedula(): void {
    this.cedulaClienteInput = '';
    this.cdr.detectChanges();
  }

  onArchivoSeleccionado(event: any): void {
    const file: File = event.target.files[0];
    if (file) {
      if (!file.type.startsWith('image/')) {
        this.errorMensaje = 'Por favor selecciona únicamente archivos de imagen (JPG, PNG, WebP).';
        return;
      }
      this.errorMensaje = null;
      this.archivoImagen = file;

      const reader = new FileReader();
      reader.onload = () => {
        this.previewImagenUrl = reader.result as string;
        this.cdr.detectChanges();
      };
      reader.readAsDataURL(file);
    }
  }

  quitarImagen(): void {
    this.archivoImagen = null;
    this.previewImagenUrl = null;
  }

  seleccionarCategoria(catId: CategoriaTicket): void {
    this.ticket.categoriaTicket = catId;
  }

  enviarTicket(): void {
    this.errorMensaje = null;

      const cedulaLimpia = (this.cedulaClienteInput || '').trim();
      const correoLimpio = (this.correoClienteInput || '').trim();

      if (!cedulaLimpia && !correoLimpio) {
        this.errorMensaje = 'Debes ingresar al menos la Cédula / NIT o el Correo Electrónico para radicar el ticket.';
        return;
      }

      if (correoLimpio && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(correoLimpio)) {
        this.errorMensaje = 'Por favor ingresa un correo electrónico válido para el monitoreo del ticket.';
        return;
      }

      if (!this.ticket.tituloTicket?.trim()) {
        this.errorMensaje = 'Por favor ingresa un título breve del problema.';
        return;
      }

      if (!this.ticket.descripcionTicket?.trim()) {
        this.errorMensaje = 'Por favor ingresa una descripción detallada de lo sucedido.';
        return;
      }

      this.enviando = true;

      const payload: Ticket = {
        tituloTicket: this.ticket.tituloTicket.trim(),
        descripcionTicket: this.ticket.descripcionTicket.trim(),
        categoriaTicket: this.ticket.categoriaTicket,
        cedulaContacto: cedulaLimpia || null,
        correoContacto: correoLimpio || null,
        cliente: cedulaLimpia ? { cedula: cedulaLimpia } : null,
        factura: this.idFacturaInput ? { idFactura: Number(this.idFacturaInput) } : null
      };

      this.ticketService.crearTicket(payload, this.archivoImagen).subscribe({
        next: (ticketCreado) => {
          this.enviando = false;
          this.ticketExitoso = ticketCreado;
          this.cdr.detectChanges();
        },
        error: (err) => {
          this.enviando = false;
          console.error('Error al radicar ticket:', err);
          this.errorMensaje = err.error?.error || err.error?.message || (typeof err.error === 'string' ? err.error : '') || err.message || 'Error al conectar con el servidor de tickets.';
          this.cdr.detectChanges();
        }
      });
    }

    radicarOtro(): void {
      this.ticketExitoso = null;
      this.ticket = {
        tituloTicket: '',
        descripcionTicket: '',
        categoriaTicket: 'CALIDAD_FORRAJE'
      };
      this.cedulaClienteInput = '';
      this.correoClienteInput = '';
      this.idFacturaInput = null;
      this.quitarImagen();
      this.errorMensaje = null;
    }

    copiarRadicado(codigo: string): void {
      navigator.clipboard.writeText(codigo);
      this.copiado = true;
      setTimeout(() => {
      this.copiado = false;
      this.cdr.detectChanges();
    }, 2500);
  }

  volver(): void {
    if (this.cliente) {
      this.router.navigate(['/perfil-cliente']);
    } else {
      this.router.navigate(['/']);
    }
  }

  cerrarSesion(): void {
    localStorage.removeItem('clienteActivo');
    this.router.navigate(['/']);
  }
}
