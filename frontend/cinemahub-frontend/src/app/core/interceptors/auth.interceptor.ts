import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { from, switchMap } from 'rxjs';

import { CognitoSessionService } from '../services/cognito-session.service';

// Adjunta el ID token de Cognito y deja que el interceptor renueve la sesión antes de cada
// petición privada. Las rutas públicas siguen funcionando sin token.
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const cognitoSession = inject(CognitoSessionService);
  return from(cognitoSession.getIdToken()).pipe(
    switchMap(token => next(token
      ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
      : req))
  );
};
