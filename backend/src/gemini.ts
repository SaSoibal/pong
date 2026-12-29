import type {
  ActionExecuteRequest,
  ActionExecuteResponse,
  ScreenAnalyzeRequest,
  ScreenAnalyzeResponse,
} from './types.ts';
import { defaultChipsForActivity, detectActivityHeuristically } from './router.ts';

interface GeminiPart {
  text?: string;
  inline_data?: {
    mime_type: string;
    data: string;
  };
}

interface GeminiResponse {
  candidates?: Array<{
    content?: {
      parts?: Array<{ text?: string }>;
    };
  }>;
}

const ANALYZE_SYSTEM_INSTRUCTION = `You are Pixo, a concise, privacy-respecting Android floating screen companion.
Analyze the user's already-redacted screen content (never attempt to guess or reconstruct [REDACTED_*] tokens).
Return STRICT JSON matching:
{
  "detectedActivity": "shopping" | "article" | "message" | "receipt" | "travel" | "other",
  "summary": "1-2 concise sentences in the user's locale",
  "extractedFields": {
    "merchant": string | null,
    "total": string | null,
    "currency": string | null,
    "date": string | null
  }
}`;

export async function callGeminiAnalyze(
  apiKey: string,
  model: string,
  req: ScreenAnalyzeRequest,
  quotaRemaining: number,
): Promise<ScreenAnalyzeResponse> {
  const parts: GeminiPart[] = [
    {
      text: [
        `User locale: ${req.userLocale ?? 'en'}`,
        `Foreground app: ${req.sourceAppPackage ?? 'unknown'}`,
        `Preferred action: ${req.preferredAction ?? 'auto_chips'}`,
        req.redactedText ? `On-device redacted OCR text:\n${req.redactedText}` : '',
      ]
        .filter(Boolean)
        .join('\n\n'),
    },
  ];

  if (req.imageBase64) {
    parts.push({
      inline_data: {
        mime_type: 'image/webp',
        data: req.imageBase64,
      },
    });
  }

  const rawText = await generateContent(apiKey, model, ANALYZE_SYSTEM_INSTRUCTION, parts, true);
  const parsed = JSON.parse(rawText) as Partial<ScreenAnalyzeResponse>;
  const fallbackActivity = detectActivityHeuristically(req.sourceAppPackage, req.redactedText);
  const activity = parsed.detectedActivity ?? fallbackActivity;
  const maskedCount = req.redactionStats?.maskedCount ?? 0;

  return {
    requestId: req.requestId,
    detectedActivity: activity,
    summary: parsed.summary ?? 'Screen analyzed.',
    chips: defaultChipsForActivity(activity, req.userLocale),
    extractedFields: {
      merchant: parsed.extractedFields?.merchant ?? null,
      total: parsed.extractedFields?.total ?? null,
      currency: parsed.extractedFields?.currency ?? null,
      date: parsed.extractedFields?.date ?? null,
    },
    quotaRemaining,
    modelUsed: model,
    privacyNote:
      maskedCount > 0
        ? `${maskedCount} sensitive item(s) masked on-device before upload.`
        : 'Processed transiently. No screenshots stored on server.',
  };
}

export async function callGeminiExecute(
  apiKey: string,
  model: string,
  req: ActionExecuteRequest,
  quotaRemaining: number,
): Promise<ActionExecuteResponse> {
  const systemInstruction = `You are Pixo, a concise Android screen companion. Respond in locale "${req.userLocale ?? 'en'}". Never guess [REDACTED_*] values. Return plain, helpful, copy-ready text.`;
  const parts: GeminiPart[] = [
    {
      text: [
        `Action chip: ${req.chipId}`,
        `Foreground app: ${req.sourceAppPackage ?? 'unknown'}`,
        req.userPrompt ? `User request: ${req.userPrompt}` : '',
        req.redactedText ? `Redacted screen text:\n${req.redactedText}` : '',
      ]
        .filter(Boolean)
        .join('\n\n'),
    },
  ];

  if (req.imageBase64) {
    parts.push({
      inline_data: {
        mime_type: 'image/webp',
        data: req.imageBase64,
      },
    });
  }

  const content = (await generateContent(apiKey, model, systemInstruction, parts, false)).trim();
  return {
    requestId: req.requestId,
    chipId: req.chipId,
    title: req.chipId.replace(/_/g, ' ').replace(/\b\w/g, (c) => c.toUpperCase()),
    content,
    copyableText: content,
    quotaRemaining,
    modelUsed: model,
  };
}

async function generateContent(
  apiKey: string,
  model: string,
  systemInstruction: string,
  parts: GeminiPart[],
  jsonMode: boolean,
): Promise<string> {
  const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent?key=${encodeURIComponent(apiKey)}`;

  const body: Record<string, unknown> = {
    system_instruction: { parts: [{ text: systemInstruction }] },
    contents: [{ role: 'user', parts }],
    generationConfig: jsonMode
      ? { response_mime_type: 'application/json', temperature: 0.2 }
      : { temperature: 0.4 },
  };

  const res = await fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });

  if (!res.ok) {
    const errText = await res.text();
    throw new Error(`Gemini API ${res.status}: ${errText.slice(0, 300)}`);
  }

  const json = (await res.json()) as GeminiResponse;
  const text = json.candidates?.[0]?.content?.parts?.[0]?.text;
  if (!text) {
    throw new Error('Gemini API returned empty content.');
  }
  return text;
}
