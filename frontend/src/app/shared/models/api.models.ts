/** TypeScript mirrors of the backend DTOs. */

export interface User {
  id: string;
  email: string;
  firstName: string;
  lastName: string;
  role: 'USER' | 'ADMIN';
  enabled: boolean;
  createdAt: string;
}

export interface TokenResponse {
  accessToken: string;
  refreshToken: string;
  expiresInSeconds: number;
  user: User;
}

export type ProjectStatus = 'DRAFT' | 'IN_PROGRESS' | 'WAITING_FOR_APPROVAL' | 'COMPLETED' | 'FAILED' | 'ARCHIVED';
export type AppType = 'WEB' | 'API' | 'WEB_WITH_API';

export interface Project {
  id: string;
  name: string;
  description: string | null;
  initialPrompt: string;
  appType: AppType;
  targetStack: string;
  language: string;
  status: ProjectStatus;
  createdAt: string;
  updatedAt: string;
  activeWorkflowId: string | null;
  currentStep: AgentType | null;
  workflowStatus: WorkflowStatus | null;
}

export interface ProjectPayload {
  name: string;
  description: string | null;
  initialPrompt: string;
  appType: AppType;
  targetStack?: string;
  language: string;
}

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface Dashboard {
  totalProjects: number;
  inProgress: number;
  waitingForApproval: number;
  completed: number;
  failed: number;
  recentProjects: Project[];
  recentActivity: { action: string; targetId: string | null; details: string | null; createdAt: string }[];
}

export type AgentType = 'REQUIREMENTS' | 'ARCHITECTURE' | 'DATABASE' | 'CODE_GENERATION' | 'TESTING' | 'REVIEW' | 'CORRECTION';
export type WorkflowStatus = 'RUNNING' | 'WAITING_FOR_APPROVAL' | 'WAITING_FOR_INPUT' | 'COMPLETED' | 'FAILED' | 'CANCELLED';

export interface Workflow {
  id: string;
  projectId: string;
  status: WorkflowStatus;
  currentStep: AgentType | null;
  correctionAttempts: number;
  message: string | null;
  startedAt: string;
  completedAt: string | null;
}

export interface AgentExecution {
  id: string;
  workflowId: string;
  agentType: AgentType;
  status: string;
  inputSummary: string | null;
  outputSummary: string | null;
  warnings: string | null;
  errorMessage: string | null;
  modelName: string | null;
  promptVersion: string | null;
  tokensInput: number | null;
  tokensOutput: number | null;
  durationMs: number | null;
  attempt: number;
  startedAt: string;
  completedAt: string | null;
}

export type SpecCollection = 'requirements' | 'architecture' | 'database-design';
export type SpecItems = 'requirements' | 'architectures' | 'database-designs';

export interface SpecDocument {
  id: string;
  projectId: string;
  kind: string;
  version: number;
  status: 'PENDING_APPROVAL' | 'NEEDS_INPUT' | 'APPROVED' | 'REJECTED' | 'OBSOLETE';
  source: 'AGENT' | 'USER';
  content: string | null;
  structuredContent: string | null;
  diagramSource: string | null;
  sqlContent: string | null;
  parentVersion: number | null;
  executionId: string | null;
  createdAt: string;
  hasRawOutput: boolean;
}

export interface ArtifactFile {
  id: string;
  name: string;
  path: string;
  type: string;
  version: number;
  contentType: string;
  checksum: string;
  sizeBytes: number;
  producer: string;
  validationStatus: string;
  executionId: string | null;
  createdAt: string;
}

export interface ArtifactList {
  version: number;
  latestVersion: number;
  files: ArtifactFile[];
}

export interface TestResult {
  id: string;
  projectId: string;
  executionId: string | null;
  codeVersion: number;
  status: 'PASSED' | 'FAILED' | 'ERROR';
  backendCompiled: boolean;
  frontendBuilt: boolean | null;
  totalTests: number;
  passedTests: number;
  failedTests: number;
  skippedTests: number;
  durationMs: number;
  details: string | null;
  logs: string | null;
  createdAt: string;
}

export interface ReviewReport {
  id: string;
  projectId: string;
  codeVersion: number;
  decision: 'APPROVED' | 'APPROVED_WITH_WARNINGS' | 'NEEDS_REVISION' | 'REJECTED';
  summary: string | null;
  report: string;
  criticalCount: number;
  majorCount: number;
  warningCount: number;
  createdAt: string;
}

export interface ReviewFinding {
  severity: 'CRITICAL' | 'MAJOR' | 'WARNING' | 'INFO';
  category: string;
  message: string;
  file: string | null;
  recommendation: string | null;
}

export interface KnowledgeDocument {
  id: string;
  name: string;
  type: string;
  shared: boolean;
  version: number;
  status: 'UPLOADED' | 'PROCESSING' | 'INDEXED' | 'FAILED';
  chunkCount: number;
  errorMessage: string | null;
  createdAt: string;
  mine: boolean;
}

export interface SearchHit {
  id: string;
  documentId: string;
  documentName: string;
  chunkIndex: number;
  content: string;
  metadata: string | null;
  score: number;
}

export interface AdminStats {
  users: number;
  projects: number;
  workflows: number;
  completedWorkflows: number;
  llmCalls: number;
  llmFailures: number;
  tokensInput: number;
  tokensOutput: number;
  knowledgeDocuments: number;
}

export interface UmlDiagrams {
  useCase: string | null;
  classDiagram: string | null;
  sequence: string | null;
  requirementsVersion: number | null;
  dataModelVersion: number | null;
}
