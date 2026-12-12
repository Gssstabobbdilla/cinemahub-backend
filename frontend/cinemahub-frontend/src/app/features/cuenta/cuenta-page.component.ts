import { Component, OnInit, inject, signal } from '@angular/core';

import { AppError } from '../../core/interceptors/error.interceptor';
import { Reservation, ReservationSeat } from '../../core/models/reservation.model';
import { User } from '../../core/models/security.model';

import { CurrentUserService } from '../../core/services/current-user.service';
import { ReservationService } from '../../core/services/reservation.service';
import { Router } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';

@Component({
  selector: 'app-cuenta-page',
  standalone: true,
  templateUrl: './cuenta-page.component.html',
  styleUrl: './cuenta-page.component.scss'
})
export class CuentaPageComponent implements OnInit {
  private reservationService = inject(ReservationService);
  private currentUser = inject(CurrentUserService);
  private authService = inject(AuthService);
  private router = inject(Router);

  userId = this.currentUser.userId;

  user = signal<User | null>(null);
  reservations = signal<Reservation[]>([]);
  loading = signal(true);
  error = signal<string | null>(null);

  expandedReservationId = signal<number | null>(null);
  reservationSeats = signal<Record<number, ReservationSeat[]>>({});

  ngOnInit(): void {
    const session = this.currentUser.session();
    if (!session) {
      this.loading.set(false);
      this.error.set('No encontramos los datos de tu sesión. Cierra sesión y vuelve a ingresar.');
      return;
    }

    // El API desplegado todavía no expone GET /users/{id}. El login ya devuelve
    // el perfil mínimo y el ID de la fila asociada en la base de datos.
    this.user.set({
      id: session.userId,
      firstName: session.firstName,
      lastName: session.lastName,
      email: session.email,
      phone: null,
      birthDate: null,
      status: 'ACTIVE',
      createdAt: ''
    });
    this.loading.set(false);
    this.loadReservations(session.userId);
  }

  private loadReservations(userId: number): void {
    this.reservationService.findByUser(userId).subscribe({
      next: reservations => this.reservations.set(reservations),
      error: (err: AppError) => this.error.set(err.message)
    });
  }

  logout(): void {
    this.authService.logout();
    this.router.navigate(['/login']);
  }

  toggleReservationSeats(reservationId: number): void {
    if (this.expandedReservationId() === reservationId) {
      this.expandedReservationId.set(null);
      return;
    }
    this.expandedReservationId.set(reservationId);
    if (this.reservationSeats()[reservationId]) return;

    this.reservationService.findSeats(reservationId).subscribe({
      next: seats => {
        this.reservationSeats.update(current => ({ ...current, [reservationId]: seats }));
      },
      error: (err: AppError) => this.error.set(err.message)
    });
  }

  getSeatsFor(reservationId: number): ReservationSeat[] {
    return this.reservationSeats()[reservationId] ?? [];
  }

}
