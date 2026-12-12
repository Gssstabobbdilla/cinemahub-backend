import { Injectable } from '@angular/core';
import type { CurrentUserSession } from './current-user.service';

const TOKEN_KEY = 'cinemahub_token';
const USER_SESSION_KEY = 'cinemahub_user_session';

// Envuelve el acceso a localStorage para que, si más adelante cambiamos la estrategia
// de almacenamiento del token (por ejemplo a una cookie httpOnly manejada por el backend),
// solo haya que tocar este archivo — nada más en la app conoce el mecanismo de storage.
@Injectable({ providedIn: 'root' })
export class TokenStorageService {
  getToken(): string | null {
    return localStorage.getItem(TOKEN_KEY);
  }

  setToken(token: string): void {
    localStorage.setItem(TOKEN_KEY, token);
  }

  clearToken(): void {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(USER_SESSION_KEY);
  }

  setUserSession(session: CurrentUserSession): void {
    localStorage.setItem(USER_SESSION_KEY, JSON.stringify(session));
  }

  getUserSession(): CurrentUserSession | null {
    const value = localStorage.getItem(USER_SESSION_KEY);
    if (!value) return null;
    try {
      const session = JSON.parse(value) as CurrentUserSession;
      if (typeof session.userId !== 'number' || !session.email || !Array.isArray(session.roles)) return null;
      return session;
    } catch {
      return null;
    }
  }

  clearUserSession(): void {
    localStorage.removeItem(USER_SESSION_KEY);
  }
}
