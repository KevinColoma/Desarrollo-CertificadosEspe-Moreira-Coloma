import { ExternalClarification } from './external-review.interface';
export interface CaseAnalyst { personId: number; name: string; }
export interface AdministrativeCase {
  caseId: number;
  subject: string;
  personId: number;
  applicantName: string;
  receivedAt: string;
  state: string;
  analystId: number | null;
  analystName: string | null;
  assignerId: number | null;
  assignedAt: string | null;
  startedAt: string | null;
  closedAt?: string | null;
}
export interface AdministrativeCaseDetail {
  caseInfo: AdministrativeCase;
  summary: string;
  requests: {
    requestId: number;
    participationId: number;
    state: string;
    category: string;
    title: string;
    startDate: string | null;
    endDate: string | null;
    functions: string[];
    clarification?: ExternalClarification | null;
  }[];
}
export interface AdministrativeCasePage {
  content: AdministrativeCase[];
  totalElements: number;
  page: number;
  size: number;
}
export interface AdministrativeCaseFilters {
  query: string | null;
  state: string | null;
  analystId: number | null;
  from: string | null;
  to: string | null;
}
