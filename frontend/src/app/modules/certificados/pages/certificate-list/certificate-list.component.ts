/**
 * Archivo: certificate-list.component.ts.
 * Modulo: certificados.
 * Que hace: muestra y gestiona el CRUD minimo de certificados.
 * Descripcion: sirve para validar la conexion entre frontend, API y Oracle.
 */
import { Component, OnInit } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { ConfirmationService, MessageService } from 'primeng/api';
import { finalize } from 'rxjs';
import { CertificateDTO, CertificateRequestDTO } from '../../interfaces/certificate-api.interface';
import { CertificateStatus } from '../../models/certificate-status.model';
import { CertificateService } from '../../services/certificate.service';


@Component({
  selector: 'app-certificate-list',
  templateUrl: './certificate-list.component.html',
  styleUrls: ['./certificate-list.component.scss'],
})
export class CertificateListComponent implements OnInit {

  certificates: CertificateDTO[] = [];
  loading = false;
  dialogVisible = false;
  saving = false;
  editingId: number | null = null;

  readonly statusOptions: { label: string; value: CertificateStatus }[] = [
    { label: 'Activo', value: 'ACTIVE' },
    { label: 'Revocado', value: 'REVOKED' },
  ];

  readonly form: FormGroup = this.formBuilder.group({
    code: ['', [Validators.required, Validators.maxLength(50)]],
    name: ['', [Validators.required, Validators.maxLength(200)]],
    description: ['', [Validators.maxLength(500)]],
    status: ['ACTIVE' as CertificateStatus, [Validators.required]],
  });

  constructor(
    private readonly formBuilder: FormBuilder,
    private readonly certificateService: CertificateService,
    private readonly messageService: MessageService,
    private readonly confirmationService: ConfirmationService,
  ) {
  }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading = true;
    this.certificateService.findAll()
      .pipe(finalize(() => (this.loading = false)))
      .subscribe({
        next: (data) => (this.certificates = data),
        error: () => this.showError('No se pudieron cargar los certificados.'),
      });
  }

  openNew(): void {
    this.editingId = null;
    this.form.reset({ status: 'ACTIVE' });
    this.dialogVisible = true;
  }

  openEdit(certificate: CertificateDTO): void {
    this.editingId = certificate.id;
    this.form.reset({
      code: certificate.code,
      name: certificate.name,
      description: certificate.description ?? '',
      status: certificate.status,
    });
    this.dialogVisible = true;
  }

  save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    const request = this.form.getRawValue() as CertificateRequestDTO;
    this.saving = true;

    const operation = this.editingId === null
      ? this.certificateService.create(request)
      : this.certificateService.update(this.editingId, request);

    operation.pipe(finalize(() => (this.saving = false))).subscribe({
      next: () => {
        this.dialogVisible = false;
        this.messageService.add({
          severity: 'success',
          summary: 'Éxito',
          detail: 'Certificado guardado correctamente.',
        });
        this.load();
      },
      error: (error) => this.showError(error?.error?.message ?? 'No se pudo guardar el certificado.'),
    });
  }

  confirmDelete(certificate: CertificateDTO): void {
    this.confirmationService.confirm({
      message: `¿Eliminar el certificado ${certificate.code}?`,
      header: 'Confirmar eliminación',
      icon: 'pi pi-exclamation-triangle',
      acceptLabel: 'Eliminar',
      rejectLabel: 'Cancelar',
      accept: () => this.delete(certificate.id),
    });
  }

  private delete(id: number): void {
    this.certificateService.delete(id).subscribe({
      next: () => {
        this.messageService.add({
          severity: 'success',
          summary: 'Éxito',
          detail: 'Certificado eliminado correctamente.',
        });
        this.load();
      },
      error: () => this.showError('No se pudo eliminar el certificado.'),
    });
  }

  private showError(detail: string): void {
    this.messageService.add({
      severity: 'error',
      summary: 'Error',
      detail,
    });
  }
}
