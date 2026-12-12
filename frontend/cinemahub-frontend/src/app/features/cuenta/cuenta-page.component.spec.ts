import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { describe, beforeEach, it, expect, vi } from 'vitest';

import { CurrentUserService, CurrentUserSession } from '../../core/services/current-user.service';
import { ReservationService } from '../../core/services/reservation.service';
import { AuthService } from '../../core/services/auth.service';
import { Router } from '@angular/router';
import { CuentaPageComponent } from './cuenta-page.component';

describe('CuentaPageComponent', () => {
  let fixture: ComponentFixture<CuentaPageComponent>;
  let session: CurrentUserSession | null;
  let reservationService: { findByUser: ReturnType<typeof vi.fn>; findSeats: ReturnType<typeof vi.fn> };
  let authService: { logout: ReturnType<typeof vi.fn> };
  let router: { navigate: ReturnType<typeof vi.fn> };

  const reservations = [{
    id: 50,
    userId: 1,
    status: 'CONFIRMED' as const,
    expiresAt: '2026-11-28T10:00:00Z',
    createdAt: '2026-11-28T09:00:00Z'
  }];

  beforeEach(() => {
    session = { userId: 1, firstName: 'Ana', lastName: 'Test', email: 'ana@example.com', roles: ['ROLE_USER'] };
    reservationService = { findByUser: vi.fn().mockReturnValue(of(reservations)), findSeats: vi.fn().mockReturnValue(of([])) };
    authService = { logout: vi.fn() };
    router = { navigate: vi.fn() };

    TestBed.configureTestingModule({
      imports: [CuentaPageComponent],
      providers: [
        { provide: CurrentUserService, useValue: { session: () => session, userId: () => session?.userId ?? null } },
        { provide: ReservationService, useValue: reservationService },
        { provide: AuthService, useValue: authService },
        { provide: Router, useValue: router }
      ]
    });

    fixture = TestBed.createComponent(CuentaPageComponent);
  });

  it('muestra el perfil de la sesión y carga las reservas del usuario', () => {
    fixture.detectChanges();

    expect(fixture.componentInstance.user()).toMatchObject({
      id: 1, firstName: 'Ana', lastName: 'Test', email: 'ana@example.com', status: 'ACTIVE'
    });
    expect(fixture.componentInstance.reservations()).toEqual(reservations);
    expect(reservationService.findByUser).toHaveBeenCalledWith(1);
  });

  it('muestra un mensaje claro si no hay una sesión disponible', () => {
    session = null;
    fixture.detectChanges();

    expect(fixture.componentInstance.user()).toBeNull();
    expect(fixture.componentInstance.error()).toContain('No encontramos los datos de tu sesión');
    expect(reservationService.findByUser).not.toHaveBeenCalled();
  });

  it('carga y cachea los asientos al expandir una reserva', () => {
    fixture.detectChanges();

    fixture.componentInstance.toggleReservationSeats(50);
    fixture.componentInstance.toggleReservationSeats(50);
    fixture.componentInstance.toggleReservationSeats(50);

    expect(reservationService.findSeats).toHaveBeenCalledTimes(1);
    expect(fixture.componentInstance.getSeatsFor(50)).toEqual([]);
  });

  it('cierra la sesión y navega al login', () => {
    fixture.componentInstance.logout();

    expect(authService.logout).toHaveBeenCalledOnce();
    expect(router.navigate).toHaveBeenCalledWith(['/login']);
  });
});
