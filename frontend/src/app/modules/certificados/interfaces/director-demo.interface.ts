/**
 * Archivo: director-demo.interface.ts. Modulo: certificados.
 * Datos del dashboard y trazabilidad tecnica de la firma simulada H2.
 */
export interface KpiMetric { label: string; value: number; }
export interface CategoryKpi { key: string; label: string; total: number; details: KpiMetric[]; }
export interface DepartmentProduction {
  department: string; projects: number; books: number; publications: number;
  groups: number; networks: number; total: number;
}
export interface PublicationYear { year: number; count: number; }
export interface QuartileCount { quartile: string; count: number; }
export interface YearCount { year: number; count: number; }
export interface DashboardOperational {
  pendingSignatures: number; receivedCases: number; assignedCases: number; inReviewCases: number;
  openCases: number; closedCases: number; issuedCertificates: number; groupedCertificates: number;
}
export interface DashboardQuality {
  booksWithIsbn: number; publicationsWithDoi: number; publicationsWithQuartile: number;
  projectsWithDepartment: number; totalBooks: number; totalPublications: number; totalProjects: number;
}
export interface DirectorDashboard {
  generatedAt?: string;
  totalProjects: number;
  finishedProjects: number;
  ongoingProjects: number;
  departments: { department: string; projects: number }[];
  categories?: CategoryKpi[];
  productionByDepartment?: DepartmentProduction[];
  publicationsByYear?: PublicationYear[];
  publicationsByQuartile?: QuartileCount[];
  projectsByYear?: YearCount[];
  operational?: DashboardOperational;
  quality?: DashboardQuality;
}
export interface DirectorDashboardFilters { year: number | null; department: string | null; }
export interface PendingSignatureFilters { query: string | null; from: string | null; to: string | null; }
export interface PendingSignature {
  caseId: number; requestId: number; reviewId: number;
  applicantName: string; title: string; analystName: string; reviewedAt: string;
}
export interface PendingSignaturePage {
  content: PendingSignature[]; totalElements: number; page: number; size: number;
}
export interface PendingReview {
  reviewId: number; analystId: number; reviewedAt: string;
  resolution: 'EMITIR' | 'OBSERVAR' | 'NO_EMITIR'; reason: string | null;
}
export interface PendingDetail {
  caseInfo: {
    caseId: number; subject: string | null; personId: number; applicantName: string;
    receivedAt: string; state: string; analystId: number | null; analystName: string | null;
    assignerId: number | null; assignedAt: string | null; startedAt: string | null; closedAt?: string | null;
  };
  summary: string | null;
  request: {
    requestId: number; participationId: number; state: string; category: string; title: string;
    startDate: string | null; endDate: string | null; functions: string[];
    clarification: { clarificationId: number; observedReviewId: number; recordedBy: number;
      recordedAt: string; reference: string; summary: string } | null;
  };
  reviews: PendingReview[];
}
export interface SignatureReceipt {
  caseId: number; requestId: number; reviewId: number; confirmedBy: number;
  confirmedAt: string; certificateId: number; identifier: string;
}
