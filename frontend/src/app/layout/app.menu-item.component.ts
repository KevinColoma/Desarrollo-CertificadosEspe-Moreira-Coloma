/**
 * Archivo: app.menu-item.component.ts.
 * Modulo: certificados.
 * Que hace: item del menu lateral.
 * Descripcion: archivo del host de desarrollo del modulo.
 */
import { Component,Input,OnDestroy,OnInit } from '@angular/core';
import { animate, state, style, transition, trigger } from '@angular/animations';
import { AppMenuItem } from './models/app-menu-items.model';
import { NavigationEnd, Router } from '@angular/router';
import { filter, Subscription } from 'rxjs';

@Component({
  selector: '[app-menuitem]',
  templateUrl: './app-menu-item.component.html',
  styleUrls: ['./app-menu-item.component.scss'],
  animations: [
    trigger('submenuAnimation', [
      state('collapsed', style({ height: '0', overflow: 'hidden', opacity: '0' })),
      state('expanded', style({ height: '*', overflow: 'visible', opacity: '1' })),
      transition('collapsed <=> expanded', animate('300ms ease-out'))
    ])
  ]
})
export class AppMenuitemComponent implements OnInit, OnDestroy {
  @Input() item!: AppMenuItem;
  @Input() index!: number;
  @Input() parentKey: string = '';

  active = false;
  isActive = false; // Para la ruta actual
  key: string = '';
  private routerSubscription?: Subscription;

  constructor(private router: Router) {}

  ngOnInit() {
    this.key = this.parentKey ? `${this.parentKey}-${this.index}` : String(this.index);
    
    // Verificar si la ruta actual coincide
    this.checkIfActive();
    
    // Escuchar cambios de ruta
    this.routerSubscription = this.router.events
      .pipe(filter(event => event instanceof NavigationEnd))
      .subscribe(() => {
        this.checkIfActive();
      });
  }

  checkIfActive() {
    if (this.item.routerLink) {
      // Verificar si la ruta actual coincide con routerLink
      this.isActive = this.router.isActive(this.item.routerLink, { 
        paths: 'exact', 
        queryParams: 'ignored', 
        matrixParams: 'ignored', 
        fragment: 'ignored' 
      });

      // Si este item está activo y tiene hijos, expandir automáticamente
      if (this.isActive && this.hasItems) {
        this.active = true;
      }
    } else if (this.hasItems) {
      // Si es un padre sin routerLink, verificar si algún hijo está activo
      this.isActive = this.hasActiveChild();
      if (this.isActive) {
        this.active = true;
      }
    }
  }

  hasActiveChild(): boolean {
    if (!this.item.items) return false;
    return this.item.items.some(child => {
      if (child.routerLink) {
        return this.router.isActive(child.routerLink, {
          paths: 'exact',
          queryParams: 'ignored',
          matrixParams: 'ignored',
          fragment: 'ignored'
        });
      }
      // Si el hijo también tiene hijos, buscar recursivamente
      if (child.items) {
        return this.checkChildRecursive(child);
      }
      return false;
    });
  }

  private checkChildRecursive(item: AppMenuItem): boolean {
    if (item.routerLink) {
      return this.router.isActive(item.routerLink, {
        paths: 'exact',
        queryParams: 'ignored',
        matrixParams: 'ignored',
        fragment: 'ignored'
      });
    }
    if (item.items) {
      return item.items.some(child => this.checkChildRecursive(child));
    }
    return false;
  }

  onItemClick(event: Event) {
    if (this.item.items && this.item.items.length > 0) {
      event.preventDefault();
      this.active = !this.active;
    } else {
      if (this.item.routerLink) {
        event.preventDefault();
        this.router.navigate([this.item.routerLink]);
      }
    }
  }

  get hasItems(): boolean {
    return !!this.item.items && this.item.items.length > 0;
  }

  get animationState(): string {
    return this.active ? 'expanded' : 'collapsed';
  }

  ngOnDestroy() {
    if (this.routerSubscription) {
      this.routerSubscription.unsubscribe();
    }
  }
}