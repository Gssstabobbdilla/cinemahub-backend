import { Component, OnInit, inject, signal } from '@angular/core';

import { AppError } from '../../core/interceptors/error.interceptor';
import { Role, User } from '../../core/models/security.model';
import { UserService } from '../../core/services/user.service';

// La fuente de autorización es Cognito, por eso esta vista solo muestra los grupos
// que el backend consulta allí y no permite editar roles relacionales que no autorizan.
@Component({
  selector: 'app-usuarios-page',
  standalone: true,
  templateUrl: './usuarios-page.component.html',
  styleUrl: './usuarios-page.component.scss'
})
export class UsuariosPageComponent implements OnInit {
  private userService = inject(UserService);

  users = signal<User[]>([]);
  userRoles = signal<Record<number, Role[]>>({});
  rolesLoaded = signal<Record<number, boolean>>({});

  loading = signal(true);
  error = signal<string | null>(null);

  ngOnInit(): void {
    this.loadUsers();
  }

  private loadUsers(): void {
    this.loading.set(true);
    this.userService.findAll().subscribe({
      next: users => {
        this.users.set(users);
        this.loading.set(false);
        users.forEach(u => this.loadRolesFor(u.id));
      },
      error: (err: AppError) => {
        this.error.set(err.message);
        this.loading.set(false);
      }
    });
  }

  private loadRolesFor(userId: number): void {
    this.userService.findRoles(userId).subscribe({
      next: roles => {
        this.userRoles.update(current => ({ ...current, [userId]: roles }));
        this.rolesLoaded.update(current => ({ ...current, [userId]: true }));
      },
      error: (err: AppError) => {
        this.error.set(`No se pudieron consultar los roles del usuario #${userId}: ${err.message}`);
        this.rolesLoaded.update(current => ({ ...current, [userId]: true }));
      }
    });
  }

  rolesFor(userId: number): Role[] {
    return this.userRoles()[userId] ?? [];
  }

  rolesAreLoaded(userId: number): boolean {
    return this.rolesLoaded()[userId] === true;
  }

}
