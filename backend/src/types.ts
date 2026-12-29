export type DetectedActivity =
  | 'shopping'
  | 'article'
  | 'message'
  | 'receipt'
  | 'travel'
  | 'other';

export type ActionType =
  | 'llm_expand'
  | 'copy_text'
  | 'share_draft'
  | 'connector_sheets'
  | 'connector_calendar';

export interface ActionChip {
  id: string;
  label: string;
  icon: 'doc' | 'translate' | 'reply' | 'sheet' | 'calendar' | 'tag' | 'search';
  actionType: ActionType;
}

export interface RedactionStats {
  maskedCount: number;
  types: string[];
}

export interface ScreenAnalyzeRequest {
  requestId: string;
  sourceAppPackage?: string;
  userLocale?: string;
  preferredAction?: 'auto_chips' | 'summarize' | 'translate_reply' | 'receipt_extract';
  redactedText?: string;
  imageBase64?: string;
  redactionStats?: RedactionStats;
}

export interface ExtractedFields {
  merchant: string | null;
  total: string | null;
  currency: string | null;
  date: string | null;
}

export interface ScreenAnalyzeResponse {
  requestId: string;
  detectedActivity: DetectedActivity;
  summary: string;
  chips: ActionChip[];
  extractedFields: ExtractedFields;
  quotaRemaining: number;
  modelUsed: string;
  privacyNote: string;
}

export interface ActionExecuteRequest {
  requestId: string;
  chipId: string;
  sourceAppPackage?: string;
  userLocale?: string;
  redactedText?: string;
  imageBase64?: string;
  userPrompt?: string;
  depth?: 'fast' | 'deep';
}

export interface ActionExecuteResponse {
  requestId: string;
  chipId: string;
  title: string;
  content: string;
  copyableText?: string;
  quotaRemaining: number;
  modelUsed: string;
}

export interface WorkflowCommitRequest {
  requestId: string;
  connector: 'google_sheets' | 'google_calendar' | 'notion';
  userConfirmed: boolean;
  payload: Record<string, string | number | null>;
}

export interface QuotaResponse {
  userId: string;
  tier: 'free' | 'pro';
  limitDaily: number;
  usedToday: number;
  remainingToday: number;
  resetAtUtc: string;
  models: {
    fast: string;
    deep: string;
    live: string;
  };
}

export interface AuthContext {
  userId: string;
  tier: 'free' | 'pro';
}
