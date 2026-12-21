export interface ReceptionParticipation {
  participationId: number;
  category: string;
  title: string;
}
export interface ReceptionApplicant {
  personId: number;
  identification: string;
  name: string;
  participations: ReceptionParticipation[];
}
export interface ReceptionCreate {
  personId: number;
  sender: string;
  subject: string;
  summary: string;
  receivedAt: string;
  participationIds: number[];
}
export interface ReceptionDetail {
  caseId: number;
  personId: number;
  applicantName: string;
  sender: string;
  subject: string;
  summary: string;
  receivedAt: string;
  state: string;
  requests: { requestId: number; participationId: number; state: string }[];
}
