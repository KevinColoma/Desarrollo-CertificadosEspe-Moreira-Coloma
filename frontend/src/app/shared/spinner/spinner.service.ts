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
  private loadingSubject = new BehaviorSubject<boolean>(false);
  loading$ = this.loadingSubject.asObservable();

  constructor(private spinner: NgxSpinnerService) {}

  show() {
    this.loadingCount++;
    if (this.loadingCount === 1) {
      queueMicrotask(() => {
        this.loadingSubject.next(true);
        this.spinner.show();
      });
    }
  }

  hide() {
    this.loadingCount--;
    if (this.loadingCount <= 0) {
      this.loadingCount = 0;
      queueMicrotask(() => {
        this.loadingSubject.next(false);
        this.spinner.hide();
      });
    }
  }
}
