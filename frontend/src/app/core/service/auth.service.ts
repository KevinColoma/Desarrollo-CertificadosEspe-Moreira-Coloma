/**
 * Archivo: auth.service.ts.
 * Modulo: certificados.
 * Que hace: centraliza el estado de autenticacion y los roles.
 * Descripcion: usa un modo simulado para desarrollo y deja listo el flujo WSO2 del proyecto base.
 */
import { Injectable } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Router } from '@angular/router';
import { OAuthService } from 'angular-oauth2-oidc';
import { BehaviorSubject, EMPTY, Observable, catchError, defer, finalize, firstValueFrom, map, of, tap, throwError } from 'rxjs';
import { environment } from 'src/environments/environment';
import { authConfig } from '../oauth.config';
import { TokenClaim } from '../token-claim.types';
import { MeResponse, MockMeResponse, UserProfile } from '../auth/auth.types';
import { MockSessionClient } from '../auth/mock-session.client';


@Injectable({ providedIn: 'root' })
export class AuthService {

  private readonly globalUserSubject = new BehaviorSubject<UserProfile | null>(null);
  private readonly rolesSubject = new BehaviorSubject<string[]>([]);
  private readonly authenticatedSubject = new BehaviorSubject<boolean>(false);
  private authReady: Promise<boolean> = Promise.resolve(false);
  private mockCheck?: { revision: number; result: Promise<boolean> };
  private mockRevision = 0;
  private readonly sessionErrorSubject = new BehaviorSubject('');
  private readonly logoutPendingSubject = new BehaviorSubject(false);

  readonly globalUser$ = this.globalUserSubject.asObservable();
  readonly roles$ = this.rolesSubject.asObservable();
  readonly isAuthenticated$ = this.authenticatedSubject.asObservable();
  readonly sessionError$ = this.sessionErrorSubject.asObservable();
  readonly logoutPending$ = this.logoutPendingSubject.asObservable();

  constructor(
    private readonly oAuthService: OAuthService,
    private readonly http: HttpClient,
    private readonly router: Router,
    private readonly mockSession: MockSessionClient,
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
      try {
        localStorage.removeItem('sigi-certificados-mock-session');
      } catch {
        // El estado de sesion no depende de que el almacenamiento este disponible.
      }
    }
  }

  whenAuthReady(): Promise<boolean> {
    return this.isMockMode() ? this.checkMockSession() : this.authReady;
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

  loginMock(alias: string): Observable<void> {
    return defer(() => {
      this.mockRevision++;
      this.sessionErrorSubject.next('');
      this.clearUser();
      return this.mockSession.open(alias).pipe(
        tap((me) => this.applyMockContext(me)),
        map(() => void 0),
        catchError((error: unknown) => throwError(() => new Error(this.mockErrorMessage(error, true)))),
      );
    });
  }

  logout(): void {
    if (this.isMockMode()) {
      if (!this.logoutPendingSubject.value) {
        this.mockRevision++;
        this.sessionErrorSubject.next('');
        this.logoutPendingSubject.next(true);
        this.mockSession.close().pipe(
          tap(() => this.finishMockLogout()),
          catchError((error: unknown) => {
            if (error instanceof HttpErrorResponse && error.status === 401) {
              this.finishMockLogout();
            } else {
              this.sessionErrorSubject.next(`No se confirmó el cierre de sesión. ${this.mockErrorMessage(error)}`);
            }
            return EMPTY;
          }),
          finalize(() => this.logoutPendingSubject.next(false)),
        ).subscribe();
      }
    } else {
      this.oAuthService.logOut();
    }
  }

  initUserContext$(): Observable<void> {
    if (this.isMockMode()) {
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

  private checkMockSession(): Promise<boolean> {
    if (this.logoutPendingSubject.value) {
      return Promise.resolve(false);
    }
    const revision = this.mockRevision;
    if (this.mockCheck?.revision === revision) {
      return this.mockCheck.result;
    }

    const result = firstValueFrom(this.mockSession.context().pipe(
      map((me) => {
        if (revision === this.mockRevision) {
          this.applyMockContext(me);
        }
        return this.isLoggedIn();
      }),
      catchError((error: unknown) => {
        if (revision === this.mockRevision) {
          const hadSession = this.isLoggedIn();
          this.clearUser();
          if (hadSession || !(error instanceof HttpErrorResponse && error.status === 401)) {
            this.sessionErrorSubject.next(this.mockErrorMessage(error));
          }
        }
        return of(this.isLoggedIn());
      }),
    )).finally(() => {
      if (this.mockCheck?.result === result) {
        this.mockCheck = undefined;
      }
    });
    this.mockCheck = { revision, result };
    return result;
  }

  private applyMockContext(me: MockMeResponse): void {
    this.globalUserSubject.next({
      username: me.username,
      nombres: me.displayName || me.username,
      correo: '',
      urlFoto: environment.mockUser.urlFoto,
    });
    this.rolesSubject.next(me.roles ?? []);
    this.sessionErrorSubject.next('');
    this.authenticatedSubject.next(true);
  }

  private clearUser(): void {
    this.globalUserSubject.next(null);
    this.rolesSubject.next([]);
    this.authenticatedSubject.next(false);
  }

  private finishMockLogout(): void {
    this.clearUser();
    void this.router.navigate(['/login']);
  }

  private mockErrorMessage(error: unknown, signingIn = false): string {
    const failure = error instanceof HttpErrorResponse ? error : undefined;
    switch (failure?.status) {
      case 401:
        return signingIn && failure.url?.endsWith(`${environment.appApiUrl}/dev/mock/session`)
          ? 'El alias no está permitido o no está disponible para esta demostración.'
          : 'La sesión ha caducado. Vuelve a iniciar sesión.';
      case 403:
        return 'No se pudo validar la solicitud de sesión. Vuelve a intentarlo.';
      case 503:
        return 'Oracle no está disponible en este momento. Inténtalo más tarde.';
      case 0:
      case 502:
      case 504:
        return 'No se pudo conectar con el backend local. Comprueba que esté iniciado.';
      default:
        return 'No se pudo completar la operación de sesión. Vuelve a intentarlo.';
    }
  }
}
