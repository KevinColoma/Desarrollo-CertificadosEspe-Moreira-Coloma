/**
 * Archivo: auth.service.ts. Modulo: certificados.
 * Centraliza el estado de autenticacion local (credenciales) y el adaptador WSO2 reservado.
 */
import { Injectable } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Router } from '@angular/router';
import { OAuthService } from 'angular-oauth2-oidc';
import { BehaviorSubject, EMPTY, Observable, catchError, defer, filter, finalize, firstValueFrom, map, of, tap, throwError } from 'rxjs';
import { environment } from 'src/environments/environment';
import { authConfig } from '../oauth.config';
import { TokenClaim } from '../token-claim.types';
import { LocalMeResponse, MeResponse, QuickAccessAccount, SessionPermissions, UserProfile } from '../auth/auth.types';
import { LocalSessionClient } from '../auth/local-session.client';

@Injectable({ providedIn: 'root' })
export class AuthService {

  private readonly globalUserSubject = new BehaviorSubject<UserProfile | null>(null);
  private readonly rolesSubject = new BehaviorSubject<string[]>([]);
  private readonly authenticatedSubject = new BehaviorSubject<boolean>(false);
  private readonly sessionPermissionsSubject = new BehaviorSubject<SessionPermissions | null>(null);
  private readonly mustChangePasswordSubject = new BehaviorSubject<boolean>(false);
  private wso2Session?: Promise<boolean>;
  private localCheck?: { revision: number; result: Promise<boolean> };
  private localRevision = 0;
  private readonly sessionErrorSubject = new BehaviorSubject('');
  private readonly logoutPendingSubject = new BehaviorSubject(false);

  readonly globalUser$ = this.globalUserSubject.asObservable();
  readonly roles$ = this.rolesSubject.asObservable();
  readonly isAuthenticated$ = this.authenticatedSubject.asObservable();
  readonly sessionPermissions$ = this.sessionPermissionsSubject.asObservable();
  readonly permissions$ = this.sessionPermissions$.pipe(map(context => context?.permissions ?? []));
  readonly sessionError$ = this.sessionErrorSubject.asObservable();
  readonly logoutPending$ = this.logoutPendingSubject.asObservable();
  readonly mustChangePassword$ = this.mustChangePasswordSubject.asObservable();

  constructor(
    private readonly oAuthService: OAuthService,
    private readonly http: HttpClient,
    private readonly router: Router,
    private readonly localSession: LocalSessionClient,
  ) {
    if (this.isWso2Mode()) {
      this.oAuthService.configure(authConfig);
    }
  }

  whenAuthReady(): Promise<boolean> {
    if (this.isLocalMode()) {
      return this.checkLocalSession();
    }
    this.wso2Session ??= this.startWso2Session();
    return this.wso2Session;
  }

  private startWso2Session(): Promise<boolean> {
    return this.oAuthService.tryLogin({
      onTokenReceived: () => this.authenticatedSubject.next(true),
    }).then((loggedIn) => {
      const valid = loggedIn || this.oAuthService.hasValidAccessToken();
      if (valid) {
        this.authenticatedSubject.next(true);
        queueMicrotask(() => this.initUserContext$().subscribe());
      }
      return valid;
    }).catch(() => false);
  }

  quickAccessAccounts(): Observable<QuickAccessAccount[]> {
    if (!this.isLocalMode()) {
      return of([]);
    }
    return this.localSession.quickAccess().pipe(catchError(() => of([])));
  }

  get globalUser(): UserProfile | null {
    return this.globalUserSubject.value;
  }

  get tokenClaims(): TokenClaim {
    if (this.isLocalMode()) {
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
    return this.isLocalMode() ? (this.globalUserSubject.value?.username ?? '') : this.tokenClaims.username;
  }

  isLoggedIn(): boolean {
    return this.authenticatedSubject.value;
  }

  isPasswordChangeRequired(): boolean {
    return this.mustChangePasswordSubject.value;
  }

  hasRole(role: string): boolean {
    return this.rolesSubject.value.includes(role);
  }

  hasPermission(permission: string): boolean {
    return this.sessionPermissionsSubject.value?.permissions.includes(permission) ?? false;
  }

  expireLocalSession(revision: number): void {
    if (!this.isCurrentLocalSession(revision)) {
      return;
    }
    this.localRevision++;
    this.clearUser();
    this.sessionErrorSubject.next('La sesión ha caducado. Vuelve a iniciar sesión.');
    void this.router.navigate(['/login']);
  }

  revokeLocalPermission(revision: number, permission: string): void {
    if (!this.isCurrentLocalSession(revision)) {
      return;
    }
    const permissions = this.sessionPermissionsSubject.value?.permissions ?? [];
    // Una comprobacion de /me iniciada antes del 403 no debe restablecer el acceso.
    this.sessionPermissionsSubject.next({
      revision: ++this.localRevision,
      permissions: permissions.filter(value => value !== permission),
    });
  }

  login(): void {
    if (this.isLocalMode()) {
      void this.router.navigate(['/login']);
      return;
    }
    if (!this.oAuthService.hasValidAccessToken()) {
      this.oAuthService.initImplicitFlow();
    }
  }

  loginLocal(username: string, password: string): Observable<void> {
    return defer(() => {
      const revision = ++this.localRevision;
      this.sessionErrorSubject.next('');
      this.clearUser();
      return this.localSession.open(username, password).pipe(
        filter(() => revision === this.localRevision),
        tap((me) => this.applyLocalContext(me)),
        map(() => void 0),
        catchError((error: unknown) => revision === this.localRevision
          ? throwError(() => new Error(this.localErrorMessage(error, true))) : EMPTY),
      );
    });
  }

  changePassword(currentPassword: string, newPassword: string): Observable<void> {
    return defer(() => {
      const revision = ++this.localRevision;
      return this.localSession.changePassword(currentPassword, newPassword).pipe(
        filter(() => revision === this.localRevision),
        tap((me) => this.applyLocalContext(me)),
        map(() => void 0),
        catchError((error: unknown) => throwError(() => new Error(this.localErrorMessage(error)))),
      );
    });
  }

  logout(): void {
    if (this.isLocalMode()) {
      if (!this.logoutPendingSubject.value) {
        const revision = ++this.localRevision;
        const previousPermissions = this.sessionPermissionsSubject.value;
        this.sessionErrorSubject.next('');
        this.logoutPendingSubject.next(true);
        this.sessionPermissionsSubject.next(null);
        this.localSession.close().pipe(
          tap(() => {
            if (revision === this.localRevision) {
              this.finishLocalLogout();
            }
          }),
          catchError((error: unknown) => {
            if (revision === this.localRevision) {
              if (error instanceof HttpErrorResponse && error.status === 401) {
                this.finishLocalLogout();
              } else {
                if (previousPermissions) {
                  this.sessionPermissionsSubject.next({ ...previousPermissions, revision });
                }
                this.sessionErrorSubject.next(`No se confirmó el cierre de sesión. ${this.localErrorMessage(error)}`);
              }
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
    if (this.isLocalMode()) {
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
          urlFoto: me.photoUrl || environment.defaultUser.urlFoto,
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

  isLocalMode(): boolean {
    return environment.authMode === 'local';
  }

  private isWso2Mode(): boolean {
    return environment.authMode === 'wso2';
  }

  private isCurrentLocalSession(revision: number): boolean {
    return this.isLocalMode() && revision === this.localRevision
      && this.sessionPermissionsSubject.value?.revision === revision;
  }

  private checkLocalSession(): Promise<boolean> {
    if (this.logoutPendingSubject.value) {
      return Promise.resolve(false);
    }
    const revision = this.localRevision;
    if (this.localCheck?.revision === revision) {
      return this.localCheck.result;
    }

    const result = firstValueFrom(this.localSession.context().pipe(
      map((me) => {
        if (revision === this.localRevision) {
          this.applyLocalContext(me);
        }
        return this.isLoggedIn();
      }),
      catchError((error: unknown) => {
        if (revision === this.localRevision) {
          const hadSession = this.isLoggedIn();
          this.clearUser();
          if (hadSession || !(error instanceof HttpErrorResponse && error.status === 401)) {
            this.sessionErrorSubject.next(this.localErrorMessage(error));
          }
        }
        return of(this.isLoggedIn());
      }),
    )).finally(() => {
      if (this.localCheck?.result === result) {
        this.localCheck = undefined;
      }
    });
    this.localCheck = { revision, result };
    return result;
  }

  private applyLocalContext(me: LocalMeResponse): void {
    const previousUser = this.globalUserSubject.value;
    if (previousUser && previousUser.username !== me.username) {
      this.localRevision++;
    }
    this.globalUserSubject.next({
      username: me.username,
      nombres: me.displayName || me.username,
      correo: me.email ?? '',
      urlFoto: environment.defaultUser.urlFoto,
    });
    this.rolesSubject.next(me.roles ?? []);
    this.sessionErrorSubject.next('');
    this.authenticatedSubject.next(true);
    this.mustChangePasswordSubject.next(me.mustChangePassword === true);
    this.sessionPermissionsSubject.next({
      revision: this.localRevision,
      permissions: [...(me.permissions ?? [])],
    });
  }

  private clearUser(): void {
    this.sessionPermissionsSubject.next(null);
    this.globalUserSubject.next(null);
    this.rolesSubject.next([]);
    this.authenticatedSubject.next(false);
    this.mustChangePasswordSubject.next(false);
  }

  private finishLocalLogout(): void {
    this.clearUser();
    void this.router.navigate(['/login']);
  }

  private localErrorMessage(error: unknown, signingIn = false): string {
    const failure = error instanceof HttpErrorResponse ? error : undefined;
    const serverMessage = typeof failure?.error?.message === 'string' ? failure.error.message : '';
    if (serverMessage && (failure?.status === 400 || failure?.status === 423)) {
      return serverMessage;
    }
    switch (failure?.status) {
      case 401:
        return signingIn ? 'Usuario o contraseña incorrectos.' : 'La sesión ha caducado. Vuelve a iniciar sesión.';
      case 403:
        return signingIn ? 'La cuenta está inactiva. Contacta al administrador.'
          : 'No tienes permisos para realizar esta operación.';
      case 423:
        return 'La cuenta está bloqueada temporalmente. Intenta más tarde.';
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
