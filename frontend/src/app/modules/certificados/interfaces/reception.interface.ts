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
export interface ReceptionApplicantCandidate {
  personId: number;
  identification: string;
  teacherId: string | null;
  name: string;
  email: string | null;
  department: string | null;
  availableParticipations: number;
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
