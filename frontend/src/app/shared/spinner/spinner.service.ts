/**
 * Archivo: spinner.service.ts.
 * Modulo: certificados.
 * Que hace: indicador de carga.
 * Descripcion: archivo del host de desarrollo del modulo.
 */
import { NgxSpinnerService } from "ngx-spinner";
import { BehaviorSubject } from "rxjs";
import { Injectable } from "@angular/core";
@Injectable({
  providedIn: 'root'
})
export class SpinnerService {

  private loadingCount = 0;
  private readonly loadingSubject = new BehaviorSubject<boolean>(false);
  readonly loading$ = this.loadingSubject.asObservable();

  constructor(private readonly spinner: NgxSpinnerService) {}

  show() {
    this.loadingCount++;
    if (this.loadingCount === 1) {
      queueMicrotask(() => {
        this.loadingSubject.next(true);
        void this.spinner.show();
      });
    }
  }

  hide() {
    this.loadingCount--;
    if (this.loadingCount <= 0) {
      this.loadingCount = 0;
      queueMicrotask(() => {
        this.loadingSubject.next(false);
        void this.spinner.hide();
      });
    }
  }
}
