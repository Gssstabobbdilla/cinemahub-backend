import { Injectable, inject } from '@angular/core';
import { fetchAuthSession, signOut } from 'aws-amplify/auth';

import { environment } from '../../../environments/environment';
import { TokenStorageService } from './token-storage.service';

@Injectable({ providedIn: 'root' })
export class CognitoSessionService {
  private tokenStorage = inject(TokenStorageService);

  get configured(): boolean {
    return Boolean(environment.cognitoUserPoolId && environment.cognitoUserPoolClientId);
  }

  async getIdToken(): Promise<string | null> {
    if (!this.configured) return this.tokenStorage.getToken();
    try {
      const session = await fetchAuthSession();
      const token = session.tokens?.idToken?.toString() ?? null;
      if (token) this.tokenStorage.setToken(token);
      return token;
    } catch {
      this.tokenStorage.clearToken();
      return null;
    }
  }

  async signOut(): Promise<void> {
    if (this.configured) await signOut();
  }
}
