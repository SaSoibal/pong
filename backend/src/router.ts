import type {
  ActionChip,
  ActionExecuteRequest,
  ActionExecuteResponse,
  DetectedActivity,
  ScreenAnalyzeRequest,
  ScreenAnalyzeResponse,
} from './types.ts';

export interface ModelConfig {
  fast: string;
  deep: string;
  live: string;
}

export function selectModelForAction(
  models: ModelConfig,
  tier: 'free' | 'pro',
  depth?: 'fast' | 'deep',
): string {
  if (depth === 'deep' && tier === 'pro') {
    return models.deep;
  }
  return models.fast;
}

export function detectActivityHeuristically(
  sourceAppPackage = '',
  redactedText = '',
): DetectedActivity {
  const pkg = sourceAppPackage.toLowerCase();
  const txt = redactedText.toLowerCase();

  if (
    /whatsapp|telegram|messenger|slack|gmail|outlook|messages/.test(pkg) ||
    /hey |hi |thanks|reply|meeting|call me/.test(txt)
  ) {
    return 'message';
  }
  if (
    /receipt|invoice|subtotal|total:|vat|tax|bdt|usd|\$|৳|order #/.test(txt)
  ) {
    return 'receipt';
  }
  if (
    /daraz|amazon|ebay|flipkart|shopify|add to cart|buy now|reviews/.test(
      `${pkg} ${txt}`,
    )
  ) {
    return 'shopping';
  }
  if (
    /flight|hotel|check-in|booking|airlines|boarding|tokyo|dhaka/.test(
      `${pkg} ${txt}`,
    )
  ) {
    return 'travel';
  }
  if (redactedText.length > 220 || /chrome|firefox|medium|news|wikipedia/.test(pkg)) {
    return 'article';
  }
  return 'other';
}

export function defaultChipsForActivity(
  activity: DetectedActivity,
  userLocale = 'en',
): ActionChip[] {
  const wantsBangla = userLocale.toLowerCase().startsWith('bn');
  switch (activity) {
    case 'message':
      return [
        { id: 'draft_reply', label: wantsBangla ? 'রিপ্লাই ড্রাফট' : 'Draft Reply', icon: 'reply', actionType: 'llm_expand' },
        { id: 'translate', label: wantsBangla ? 'বাংলায় অনুবাদ' : 'Translate', icon: 'translate', actionType: 'llm_expand' },
        { id: 'summarize', label: wantsBangla ? 'সারাংশ' : 'Summarize Thread', icon: 'doc', actionType: 'llm_expand' },
      ];
    case 'receipt':
      return [
        { id: 'extract_receipt', label: wantsBangla ? 'রসিদ এক্সট্রাক্ট' : 'Extract Expense', icon: 'sheet', actionType: 'llm_expand' },
        { id: 'save_sheets', label: wantsBangla ? 'Sheets-এ সেভ' : 'Save to Sheets', icon: 'sheet', actionType: 'connector_sheets' },
        { id: 'copy_json', label: wantsBangla ? 'কপি করুন' : 'Copy Details', icon: 'doc', actionType: 'copy_text' },
      ];
    case 'shopping':
      return [
        { id: 'product_pros_cons', label: wantsBangla ? 'ভালো ও খারাপ দিক' : 'Key Specs & Value', icon: 'tag', actionType: 'llm_expand' },
        { id: 'compare_tip', label: wantsBangla ? 'কেনার টিপস' : 'Compare Checklist', icon: 'search', actionType: 'llm_expand' },
        { id: 'translate', label: wantsBangla ? 'বাংলায় অনুবাদ' : 'Translate Page', icon: 'translate', actionType: 'llm_expand' },
      ];
    case 'travel':
      return [
        { id: 'extract_trip', label: wantsBangla ? 'ট্রিপ ডিটেইলস' : 'Extract Trip Info', icon: 'calendar', actionType: 'llm_expand' },
        { id: 'save_calendar', label: wantsBangla ? 'ক্যালেন্ডারে যোগ' : 'Add to Calendar', icon: 'calendar', actionType: 'connector_calendar' },
        { id: 'summarize', label: wantsBangla ? 'সারাংশ' : 'Summarize', icon: 'doc', actionType: 'llm_expand' },
      ];
    default:
      return [
        { id: 'summarize', label: wantsBangla ? 'সারাংশ করুন' : 'Summarize Screen', icon: 'doc', actionType: 'llm_expand' },
        { id: 'translate', label: wantsBangla ? 'অনুবাদ করুন' : 'Translate', icon: 'translate', actionType: 'llm_expand' },
        { id: 'draft_reply', label: wantsBangla ? 'উত্তর লিখুন' : 'Draft Note / Reply', icon: 'reply', actionType: 'llm_expand' },
      ];
  }
}

export function buildLocalFallbackAnalyze(
  req: ScreenAnalyzeRequest,
  quotaRemaining: number,
  modelUsed: string,
): ScreenAnalyzeResponse {
  const redactedText = (req.redactedText ?? '').trim();
  const activity = detectActivityHeuristically(req.sourceAppPackage, redactedText);
  const maskedCount = req.redactionStats?.maskedCount ?? 0;

  const merchantMatch = redactedText.match(/(?:merchant|store|from)[:\s]+([^\n,]{2,40})/i);
  const totalMatch = redactedText.match(/(?:total|amount)[:\s]*([৳$€£]|BDT|USD)?\s*([\d,]+(?:\.\d{1,2})?)/i);

  const snippet = redactedText
    ? redactedText.slice(0, 140) + (redactedText.length > 140 ? '…' : '')
    : 'Screen image received. Choose an action chip to inspect.';

  return {
    requestId: req.requestId,
    detectedActivity: activity,
    summary: `[Dev Mock] Detected ${activity} screen: ${snippet}`,
    chips: defaultChipsForActivity(activity, req.userLocale),
    extractedFields: {
      merchant: merchantMatch?.[1]?.trim() ?? null,
      total: totalMatch?.[2]?.trim() ?? null,
      currency: totalMatch?.[1]?.trim() ?? null,
      date: null,
    },
    quotaRemaining,
    modelUsed,
    privacyNote:
      maskedCount > 0
        ? `${maskedCount} sensitive item(s) masked on-device before upload.`
        : 'Processed transiently. No screenshots stored on server.',
  };
}

export function buildLocalFallbackExecute(
  req: ActionExecuteRequest,
  quotaRemaining: number,
  modelUsed: string,
): ActionExecuteResponse {
  const text = (req.redactedText ?? req.userPrompt ?? '').trim();
  const short = text ? text.slice(0, 220) : 'captured screen content';
  const wantsBangla = (req.userLocale ?? '').toLowerCase().startsWith('bn');

  let title = 'Pixo Result';
  let content = `[Dev Mock] Processed "${req.chipId}" for: ${short}`;
  let copyableText = content;

  if (req.chipId === 'draft_reply') {
    title = wantsBangla ? 'রিপ্লাই ড্রাফট' : 'Suggested Reply';
    content = wantsBangla
      ? 'ধন্যবাদ আপনার মেসেজের জন্য! আমি বিষয়টি দেখে দ্রুত কনফার্ম করছি।'
      : 'Thanks for the update! Let me review this and get back to you shortly.';
    copyableText = content;
  } else if (req.chipId === 'translate') {
    title = wantsBangla ? 'বাংলা অনুবাদ' : 'Translation';
    content = `[Dev Mock translation for ${req.userLocale ?? 'en'}]: ${short}`;
    copyableText = content;
  } else if (req.chipId === 'summarize') {
    title = wantsBangla ? 'মূল সারাংশ' : 'Quick Summary';
    content = `• Main topic detected from ${req.sourceAppPackage ?? 'active screen'}\n• Key excerpt: ${short}`;
    copyableText = content;
  } else if (req.chipId === 'extract_receipt') {
    title = 'Extracted Expense';
    content = `Merchant: Pending Gemini key\nSource: ${short}`;
    copyableText = content;
  }

  return {
    requestId: req.requestId,
    chipId: req.chipId,
    title,
    content,
    copyableText,
    quotaRemaining,
    modelUsed,
  };
}
