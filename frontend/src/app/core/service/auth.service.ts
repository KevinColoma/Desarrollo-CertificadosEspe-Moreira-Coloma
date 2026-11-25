/**
 * Archivo: auth.service.ts.
 * Modulo: certificados.
 * Que hace: centraliza el estado de autenticacion y los roles.
 * Descripcion: usa un modo simulado para desarrollo y deja listo el flujo WSO2 del proyecto base.
 */
import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { OAuthService } from 'angular-oauth2-oidc';
import { BehaviorSubject, Observable, catchError, map, of, tap } from 'rxjs';
import { environment } from 'src/environments/environment';
import { authConfig } from '../oauth.config';
import { TokenClaim } from '../token-claim.types';
import { MeResponse, UserProfile, UserRole } from '../auth/auth.types';


@Injectable({ providedIn: 'root' })
export class AuthService {

  private readonly mockSessionKey = 'sigi-certificados-mock-session';

  private readonly globalUserSubject = new BehaviorSubject<UserProfile | null>(null);
  private readonly rolesSubject = new BehaviorSubject<string[]>([]);
  private readonly authenticatedSubject = new BehaviorSubject<boolean>(false);
  private authReady: Promise<boolean> = Promise.resolve(false);

  readonly globalUser$ = this.globalUserSubject.asObservable();
  readonly roles$ = this.rolesSubject.asObservable();
  readonly isAuthenticated$ = this.authenticatedSubject.asObservable();

  constructor(
    private readonly oAuthService: OAuthService,
    private readonly http: HttpClient,
    private readonly router: Router,
  ) {
    if (this.isWso2Mode()) {
      this.oAuthService.configure(authConfig);
      this.authReady = this.oAuthService.tryLogin({
        onTokenReceived: () => this.authenticatedSubject.next(true),
      }).then((loggedIn) => {
        const valid = loggedIn || this.oAuthService.hasValidAccessToken();
        if (valid) {
          this.authenticatedSubject.next(true);
          Promise.resolve().then(() => this.initUserContext$().subscribe());
        }
        return valid;
      }).catch(() => false);
    } else {
      this.restoreMockSession();
      this.authReady = Promise.resolve(this.isLoggedIn());
    }
  }

  whenAuthReady(): Promise<boolean> {
    return this.authReady;
  }

  get globalUser(): UserProfile | null {
    return this.globalUserSubject.value;
  }

  get tokenClaims(): TokenClaim {
    if (this.isMockMode()) {
      const user = this.globalUserSubject.value;
      return {
        familyName: '',
        givenName: user?.nombres ?? '',
        email: user?.correo ?? '',
        preferredUsername: user?.username ?? '',
        name: user?.nombres ?? '',
        username: user?.username ?? '',
      };
    }

    const claims = this.oAuthService.getIdentityClaims() as Record<string, string> | null;
    return {
      familyName: claims?.['family_name'] ?? '',
      givenName: claims?.['given_name'] ?? '',
      email: claims?.['email'] ?? '',
      preferredUsername: claims?.['preferred_username'] ?? '',
      name: claims?.['name'] ?? '',
      username: claims?.['sub'] ?? '',
    };
  }

  get username(): string {
    return this.isMockMode() ? (this.globalUserSubject.value?.username ?? '') : this.tokenClaims.username;
  }

  isLoggedIn(): boolean {
    return this.authenticatedSubject.value;
  }

  hasRole(role: string): boolean {
    return this.rolesSubject.value.includes(role);
  }

  login(): void {
    if (this.isMockMode()) {
      this.router.navigate(['/login']);
      return;
    }
    if (!this.oAuthService.hasValidAccessToken()) {
      this.oAuthService.initImplicitFlow();
    }
  }

  loginMock(role: UserRole, username = 'mock.user'): void {
    const profile: UserProfile = {
      username,
      nombres: environment.mockUser.nombres,
      correo: environment.mockUser.correo,
      urlFoto: environment.mockUser.urlFoto,
    };

    this.globalUserSubject.next(profile);
    this.rolesSubject.next([role]);
    this.authenticatedSubject.next(true);

    localStorage.setItem(this.mockSessionKey, JSON.stringify({ role, profile }));
    this.router.navigate(['/certificados']);
  }

  logout(): void {
    if (this.isMockMode()) {
      localStorage.removeItem(this.mockSessionKey);
      this.globalUserSubject.next(null);
      this.rolesSubject.next([]);
      this.authenticatedSubject.next(false);
      this.router.navigate(['/login']);
      return;
    }
    this.oAuthService.logOut();
  }

  initUserContext$(): Observable<void> {
    if (this.isMockMode()) {
      this.restoreMockSession();
      return of(void 0);
    }

    if (!this.oAuthService.hasValidAccessToken()) {
      return of(void 0);
    }

    return this.http.get<MeResponse>(`${environment.appApiUrl}/private/me`).pipe(
      tap((me) => {
        this.globalUserSubject.next({
          username: me.username,
          nombres: me.displayName || me.username,
          correo: me.email,
          urlFoto: me.photoUrl || environment.mockUser.urlFoto,
          institutionalId: me.institutionalId,
          identification: me.identification,
          personalEmail: me.personalEmail,
          personType: me.personType,
          location: me.location,
          degree: me.degree,
          escalafon: me.escalafon,
          nationality: me.nationality,
          gender: me.gender,
        });
        this.rolesSubject.next(me.roles ?? []);
        this.authenticatedSubject.next(true);
      }),
      map(() => void 0),
      catchError(() => of(void 0)),
    );
  }

  isMockMode(): boolean {
    return environment.authMode === 'mock';
  }

  private isWso2Mode(): boolean {
    return environment.authMode === 'wso2';
  }

  private restoreMockSession(): void {
    if (!this.isMockMode()) {
      return;
    }

    const raw = localStorage.getItem(this.mockSessionKey);
    if (!raw) {
      return;
    }

    try {
      const session = JSON.parse(raw) as { role: UserRole; profile: UserProfile };
      this.globalUserSubject.next(session.profile);
      this.rolesSubject.next([session.role]);
      this.authenticatedSubject.next(true);
    } catch {
      localStorage.removeItem(this.mockSessionKey);
    }
  }
}
