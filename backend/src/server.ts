import http from 'node:http';
import { authenticateRequest, AuthError } from './auth.ts';
import { QuotaExceededError, QuotaStore } from './quota.ts';
import {
  buildLocalFallbackAnalyze,
  buildLocalFallbackExecute,
  selectModelForAction,
} from './router.ts';
import { callGeminiAnalyze, callGeminiExecute } from './gemini.ts';
import type {
  ActionExecuteRequest,
  ScreenAnalyzeRequest,
  WorkflowCommitRequest,
} from './types.ts';

export interface ServerConfig {
  port: number;
  devMode: boolean;
  requireAppCheck: boolean;
  geminiApiKey: string;
  models: { fast: string; deep: string; live: string };
  quotaFreeDaily: number;
  quotaProDaily: number;
  maxImageBase64Chars: number;
}

export function loadConfig(env: NodeJS.ProcessEnv = process.env): ServerConfig {
  return {
    port: Number(env.PORT ?? 8787),
    devMode: (env.DEV_MODE ?? 'true') === 'true',
    requireAppCheck: (env.REQUIRE_APP_CHECK ?? 'true') === 'true',
    geminiApiKey: env.GEMINI_API_KEY ?? '',
    models: {
      fast: env.MODEL_FAST ?? 'gemini-3.5-flash-lite',
      deep: env.MODEL_DEEP ?? 'gemini-3.8-flash',
      live: env.MODEL_LIVE ?? 'gemini-live-1',
    },
    quotaFreeDaily: Number(env.QUOTA_FREE_DAILY ?? 20),
    quotaProDaily: Number(env.QUOTA_PRO_DAILY ?? 200),
    maxImageBase64Chars: Number(env.MAX_IMAGE_BASE64_CHARS ?? 400_000),
  };
}

export function createPixoServer(config: ServerConfig): http.Server {
  const quotaStore = new QuotaStore(
    { freeDaily: config.quotaFreeDaily, proDaily: config.quotaProDaily },
    config.models,
  );

  return http.createServer(async (req, res) => {
    setCorsHeaders(res);

    if (req.method === 'OPTIONS') {
      res.writeHead(204);
      res.end();
      return;
    }

    const url = new URL(req.url ?? '/', `http://${req.headers.host ?? 'localhost'}`);

    try {
      if (req.method === 'GET' && url.pathname === '/health') {
        sendJson(res, 200, {
          ok: true,
          service: 'pixo-backend',
          mode: config.geminiApiKey ? 'gemini-live-api' : 'dev-mock',
          models: config.models,
        });
        return;
      }

      const auth = authenticateRequest(req.headers, {
        devMode: config.devMode,
        requireAppCheck: config.requireAppCheck,
      });

      if (req.method === 'GET' && url.pathname === '/v1/user/quota') {
        sendJson(res, 200, quotaStore.getQuota(auth));
        return;
      }

      if (req.method === 'POST' && url.pathname === '/v1/screen/analyze') {
        const body = await readJsonBody<ScreenAnalyzeRequest>(req);
        if (!body.requestId) {
          sendJson(res, 400, { error: 'requestId is required.' });
          return;
        }
        if (body.imageBase64 && body.imageBase64.length > config.maxImageBase64Chars) {
          sendJson(res, 413, { error: 'Redacted image exceeds size limit (downscale to <=1024px WebP).' });
          return;
        }

        const updatedQuota = quotaStore.consume(auth, 1);
        const model = selectModelForAction(config.models, auth.tier, 'fast');

        const result = config.geminiApiKey
          ? await callGeminiAnalyze(config.geminiApiKey, model, body, updatedQuota.remainingToday)
          : buildLocalFallbackAnalyze(body, updatedQuota.remainingToday, model);

        sendJson(res, 200, result);
        return;
      }

      if (req.method === 'POST' && url.pathname === '/v1/action/execute') {
        const body = await readJsonBody<ActionExecuteRequest>(req);
        if (!body.requestId || !body.chipId) {
          sendJson(res, 400, { error: 'requestId and chipId are required.' });
          return;
        }
        if (body.imageBase64 && body.imageBase64.length > config.maxImageBase64Chars) {
          sendJson(res, 413, { error: 'Redacted image exceeds size limit.' });
          return;
        }

        const cost = body.depth === 'deep' && auth.tier === 'pro' ? 2 : 1;
        const updatedQuota = quotaStore.consume(auth, cost);
        const model = selectModelForAction(config.models, auth.tier, body.depth);

        const result = config.geminiApiKey
          ? await callGeminiExecute(config.geminiApiKey, model, body, updatedQuota.remainingToday)
          : buildLocalFallbackExecute(body, updatedQuota.remainingToday, model);

        sendJson(res, 200, result);
        return;
      }

      if (req.method === 'POST' && url.pathname === '/v1/workflow/commit') {
        const body = await readJsonBody<WorkflowCommitRequest>(req);
        if (!body.userConfirmed) {
          sendJson(res, 400, {
            error: 'Explicit userConfirmed=true is required before committing workflow actions.',
          });
          return;
        }
        // Phase 2 hook: execute OAuth Sheets / Calendar / Notion API calls here
        sendJson(res, 202, {
          requestId: body.requestId,
          connector: body.connector,
          status: 'queued_phase2_connector',
          receivedKeys: Object.keys(body.payload ?? {}),
        });
        return;
      }

      sendJson(res, 404, { error: `Route not found: ${req.method} ${url.pathname}` });
    } catch (err) {
      if (err instanceof AuthError) {
        sendJson(res, err.statusCode, { error: err.message });
        return;
      }
      if (err instanceof QuotaExceededError) {
        sendJson(res, err.statusCode, { error: err.message, quota: err.quota });
        return;
      }
      const message = err instanceof Error ? err.message : 'Internal server error';
      sendJson(res, 500, { error: message });
    }
  });
}

function setCorsHeaders(res: http.ServerResponse): void {
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Methods', 'GET,POST,OPTIONS');
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type,Authorization,X-Firebase-AppCheck,X-Dev-User-Id,X-Dev-Tier');
}

function sendJson(res: http.ServerResponse, status: number, payload: unknown): void {
  const data = JSON.stringify(payload);
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Content-Length': Buffer.byteLength(data),
  });
  res.end(data);
}

function readJsonBody<T>(req: http.IncomingMessage): Promise<T> {
  return new Promise((resolve, reject) => {
    const chunks: Buffer[] = [];
    let total = 0;
    const maxBytes = 1_000_000;

    req.on('data', (chunk: Buffer) => {
      total += chunk.length;
      if (total > maxBytes) {
        reject(new Error('Payload too large'));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on('end', () => {
      try {
        const raw = Buffer.concat(chunks).toString('utf8');
        resolve(raw ? (JSON.parse(raw) as T) : ({} as T));
      } catch {
        reject(new Error('Invalid JSON body'));
      }
    });
    req.on('error', reject);
  });
}

const isMain = import.meta.url === `file://${process.argv[1]}`;
if (isMain) {
  const config = loadConfig();
  const server = createPixoServer(config);
  server.listen(config.port, () => {
    console.log(
      `[pixo-backend] Listening on http://localhost:${config.port} (devMode=${config.devMode}, gemini=${config.geminiApiKey ? 'live' : 'mock'})`,
    );
  });
}
