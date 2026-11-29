import { Component, inject, signal } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { CurrentUserService } from '../../../core/services/current-user.service';

interface NavItem {
  label: string;
  path: string;
  adminOnly?: boolean;
}

// Barra superior estilo Cinemark: fondo negro, acento rojo, logo + links.
// No sabe nada de cuándo debe ocultarse — esa decisión la toma AppComponent
// leyendo `data: { hideNav: true }` de la ruta activa (ver login más abajo).
@Component({
  selector: 'app-nav-bar',
  standalone: true,
  imports: [RouterLink, RouterLinkActive],
  templateUrl: './nav-bar.component.html',
  styleUrl: './nav-bar.component.scss'
})
export class NavBarComponent {
  currentUser = inject(CurrentUserService);
  mobileMenuOpen = signal(false);

  navItems: NavItem[] = [
    { label: 'Películas', path: '/cartelera' },
    { label: 'Checkout', path: '/checkout' },
    { label: 'Mi cuenta', path: '/cuenta' },
    { label: 'Administración', path: '/admin', adminOnly: true }
  ];

  toggleMobileMenu(): void {
    this.mobileMenuOpen.update(open => !open);
  }

  closeMobileMenu(): void {
    this.mobileMenuOpen.set(false);
  }
}
