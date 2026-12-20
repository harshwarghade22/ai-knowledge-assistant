/** Shapes of the backend's JSON, matching the Spring DTOs. */

export type Role = 'ADMIN' | 'MEMBER';
export type DocumentStatus = 'QUEUED' | 'PROCESSING' | 'READY' | 'FAILED';

export interface TokenResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
}

export interface Workspace {
  id: string;
  name: string;
  role: Role;
  createdAt: string;
}

export interface Member {
  userId: string;
  email: string;
  role: Role;
  joinedAt: string;
}

export interface DocumentInfo {
  id: string;
  fileName: string;
  contentType: string;
  sizeBytes: number;
  status: DocumentStatus;
  failureReason: string | null;
  uploadedBy: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

/** {@code number} is the [n] marker used in the answer text. */
export interface Citation {
  number: number;
  documentId: string | null;
  fileName: string;
  pageNumber: number | null;
  snippet: string;
}

export interface AnswerResponse {
  questionId: string;
  answer: string;
  citations: Citation[];
  cached: boolean;
  latencyMs: number;
}

export interface QuestionRecord {
  id: string;
  userId: string | null;
  question: string;
  answer: string;
  citations: Citation[];
  cached: boolean;
  latencyMs: number;
  promptTokens: number;
  completionTokens: number;
  createdAt: string;
}

export interface Usage {
  from: string;
  to: string;
  questions: number;
  cachedQuestions: number;
  promptTokens: number;
  completionTokens: number;
  estimatedCostUsd: number;
}

/** The backend's error body: {code, message, details}. */
export interface ApiError {
  code: string;
  message: string;
  details?: Record<string, string>;
}
