/**
 * Archivo: director-demo.interface.ts. Modulo: certificados.
 * Datos del dashboard y trazabilidad tecnica de la firma simulada H2.
 */
export interface DirectorDashboard {
  totalProjects: number;
  finishedProjects: number;
  ongoingProjects: number;
  departments: { department: string; projects: number }[];
}
export interface PendingSignature {
  caseId: number; requestId: number; reviewId: number;
  applicantName: string; title: string; analystName: string; reviewedAt: string;
}
export interface PendingSignaturePage {
  content: PendingSignature[]; totalElements: number; page: number; size: number;
}
export interface SignatureReceipt {
  caseId: number; requestId: number; reviewId: number; confirmedBy: number;
  confirmedAt: string; certificateId: number; identifier: string;
}
