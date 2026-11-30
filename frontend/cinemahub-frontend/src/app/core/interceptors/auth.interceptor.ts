import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { from, switchMap } from 'rxjs';

import { environment } from '../../../environments/environment';
import { CognitoSessionService } from '../services/cognito-session.service';

// Adjunta el ID token de Cognito y deja que el interceptor renueve la sesión antes de cada
// petición privada. Las rutas públicas siguen funcionando sin token.
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  if (isPublicRead(req)) return next(req);

  const cognitoSession = inject(CognitoSessionService);
  return from(cognitoSession.getIdToken()).pipe(
    switchMap(token => next(token
      ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
      : req))
  );
};

function isPublicRead(req: Parameters<HttpInterceptorFn>[0]): boolean {
  if (req.method !== 'GET') return false;

  const origin = typeof window === 'undefined' ? 'https://localhost' : window.location.origin;
  const apiPath = new URL(req.url, origin).pathname.replace(/\/$/, '');
  const apiBasePath = new URL(environment.apiUrl, origin).pathname.replace(/\/$/, '');
  if (!apiPath.startsWith(`${apiBasePath}/`)) return false;

  const route = apiPath.slice(apiBasePath.length);
  return route === '/movies'
    || /^\/movies\/\d+$/.test(route)
    || route === '/showtimes'
    || /^\/showtimes\/\d+$/.test(route)
    || /^\/showtimes\/\d+\/seats$/.test(route);
}
