export type ExternalResolution = 'EMITIR' | 'OBSERVAR' | 'NO_EMITIR';
export interface ExternalDecision { resolution: ExternalResolution; reason: string; expectedReviewId?: number; }
export interface ExternalClarification {
  clarificationId: number;
  observedReviewId: number;
  recordedBy: number;
  recordedAt: string;
  reference: string;
  summary: string;
}
export interface ClarificationInput { observedReviewId: number; reference: string; summary: string; }
export interface ClarificationContext {
  caseId: number;
  requestId: number;
  state: string;
  observedReviewId: number | null;
  observedReason: string | null;
  clarification: ExternalClarification | null;
}
export interface ExternalReviewHistory {
  caseId: number;
  requestId: number;
  state: string;
  certificate: { certificateId: number; identifier: string; issuedAt: string } | null;
  clarification?: ExternalClarification | null;
  signature?: import('./director-demo.interface').SignatureReceipt | null;
  reviews: { reviewId: number; analystId: number; reviewedAt: string; resolution: ExternalResolution; reason: string | null }[];
}
