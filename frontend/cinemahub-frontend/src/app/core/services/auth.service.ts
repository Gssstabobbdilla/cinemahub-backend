import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { confirmSignUp, fetchAuthSession, signIn as cognitoSignIn, signUp as cognitoSignUp } from 'aws-amplify/auth';
import { Observable, defer, from, map, switchMap, tap, throwError } from 'rxjs';

import { environment } from '../../../environments/environment';
import { AuthResponse, LoginRequest } from '../models/auth.model';
import { RegisterUserRequest } from '../models/security.model';
import { CognitoSessionService } from './cognito-session.service';
import { CurrentUserService } from './current-user.service';
import { TokenStorageService } from './token-storage.service';

export interface RegistrationResult {
  needsConfirmation: boolean;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private http = inject(HttpClient);
  private tokenStorage = inject(TokenStorageService);
  private currentUser = inject(CurrentUserService);
  private cognitoSession = inject(CognitoSessionService);
  private apiUrl = environment.apiUrl;

  login(request: LoginRequest): Observable<AuthResponse> {
    if (!this.cognitoSession.configured) {
      return throwError(() => new Error('Falta configurar el User Pool y el App Client de Cognito.'));
    }

    const email = request.email.trim().toLowerCase();
    return defer(() => from(this.getIdTokenForLogin(email, request.password))).pipe(
      switchMap(token => this.http.post<AuthResponse>(`${this.apiUrl}/users/me`, {}, {
        headers: { Authorization: `Bearer ${token}` }
      }).pipe(tap(response => this.onAuthenticated(response, token))))
    );
  }

  register(request: RegisterUserRequest): Observable<RegistrationResult> {
    if (!this.cognitoSession.configured) {
      return throwError(() => new Error('Falta configurar el User Pool y el App Client de Cognito.'));
    }

    const email = request.email.trim().toLowerCase();
    return defer(() => from(cognitoSignUp({
      username: email,
      password: request.password,
      options: {
        userAttributes: {
          email,
          given_name: request.firstName.trim(),
          family_name: request.lastName.trim()
        }
      }
    }))).pipe(
      map(result => ({ needsConfirmation: result.nextStep.signUpStep === 'CONFIRM_SIGN_UP' }))
    );
  }

  confirmRegistration(email: string, password: string, confirmationCode: string): Observable<AuthResponse> {
    const normalizedEmail = email.trim().toLowerCase();
    return defer(() => from(confirmSignUp({
      username: normalizedEmail,
      confirmationCode: confirmationCode.trim()
    }))).pipe(
      switchMap(result => result.isSignUpComplete
        ? this.login({ email: normalizedEmail, password })
        : throwError(() => new Error('Cognito no completó la confirmación del correo.')))
    );
  }

  logout(): void {
    void this.cognitoSession.signOut().catch(() => undefined);
    this.tokenStorage.clearToken();
    this.currentUser.clear();
  }

  private onAuthenticated(response: AuthResponse, token: string): void {
    this.tokenStorage.setToken(token);
    this.currentUser.setSession({
      userId: response.userId,
      firstName: response.firstName,
      lastName: response.lastName,
      email: response.email,
      roles: response.roles
    });
  }

  private async getIdTokenForLogin(email: string, password: string): Promise<string> {
    const currentSession = await fetchAuthSession();
    const currentToken = currentSession.tokens?.idToken;
    if (currentToken) {
      const currentEmail = String(currentToken.payload['email'] ?? '').trim().toLowerCase();
      if (currentEmail === email) return currentToken.toString();

      await this.cognitoSession.signOut();
      this.tokenStorage.clearToken();
      this.currentUser.clear();
    }

    const result = await cognitoSignIn({ username: email, password });
    if (!result.isSignedIn) {
      throw new Error('Cognito requiere un paso adicional para iniciar sesión.');
    }

    const session = await fetchAuthSession();
    const token = session.tokens?.idToken?.toString();
    if (!token) throw new Error('Cognito no devolvió un ID token.');
    return token;
  }
}
