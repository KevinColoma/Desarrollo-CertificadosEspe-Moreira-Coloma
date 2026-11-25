/**
 * Archivo: app-menu-items.model.ts.
 * Modulo: certificados.
 * Que hace: item del menu lateral.
 * Descripcion: archivo del host de desarrollo del modulo.
 */
export interface AppMenuItem {
  label: string;
  icon?: {
    type: 'prime' | 'material';
    value: string;
  };
  routerLink?: string;
  items?: AppMenuItem[];
  visible?: boolean; // para controlar la visibilidad del menú según roles
}