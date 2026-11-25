/**
 * Archivo: spinner.module.ts.
 * Modulo: certificados.
 * Que hace: indicador de carga.
 * Descripcion: archivo del host de desarrollo del modulo.
 */
import { CommonModule } from "@angular/common";
import { NgModule } from "@angular/core";
import { NgxSpinnerModule } from "ngx-spinner";
import { SpinnerComponent } from "./spinner.component";

@NgModule({
    declarations: [SpinnerComponent],
    imports: [CommonModule, NgxSpinnerModule],
    exports: [SpinnerComponent],
})
export class SpinnerModule {
}