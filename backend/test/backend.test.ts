import { describe, it, before, after } from 'node:test';
import assert from 'node:assert/strict';
import type http from 'node:http';
import type { AddressInfo } from 'node:net';
import { createPixoServer, loadConfig } from '../src/server.ts';

describe('pixo-backend proxy', () => {
  let server: http.Server;
  let baseUrl: string;

  before(async () => {
    const config = loadConfig({
      DEV_MODE: 'true',
      GEMINI_API_KEY: '',
      QUOTA_FREE_DAILY: '2',
      QUOTA_PRO_DAILY: '10',
      MODEL_FAST: 'gemini-3.5-flash-lite',
      MODEL_DEEP: 'gemini-3.8-flash',
      MODEL_LIVE: 'gemini-live-1',
    });
    server = createPixoServer(config);
    await new Promise<void>((resolve) => server.listen(0, resolve));
    const addr = server.address() as AddressInfo;
    baseUrl = `http://127.0.0.1:${addr.port}`;
  });

  after(async () => {
    await new Promise<void>((resolve, reject) =>
      server.close((err) => (err ? reject(err) : resolve())),
    );
  });

  it('returns healthy status without auth', async () => {
    const res = await fetch(`${baseUrl}/health`);
    assert.equal(res.status, 200);
    const body = (await res.json()) as Record<string, unknown>;
    assert.equal(body.ok, true);
    assert.equal(body.mode, 'dev-mock');
  });

  it('rejects unauthenticated requests to /v1/screen/analyze', async () => {
    const res = await fetch(`${baseUrl}/v1/screen/analyze`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ requestId: 'r0' }),
    });
    assert.equal(res.status, 401);
  });

  it('classifies receipt screens, redacts privacy note, and enforces daily quota', async () => {
    const headers = {
      'Content-Type': 'application/json',
      'X-Dev-User-Id': 'user-free-1',
      'X-Dev-Tier': 'free',
    };

    const r1 = await fetch(`${baseUrl}/v1/screen/analyze`, {
      method: 'POST',
      headers,
      body: JSON.stringify({
        requestId: 'r1',
        sourceAppPackage: 'com.google.android.apps.photos',
        userLocale: 'bn-BD',
        redactedText: 'Store: Shwapno\nTotal: BDT 1,250.00\nOTP: [REDACTED_OTP]',
        redactionStats: { maskedCount: 1, types: ['OTP'] },
      }),
    });
    assert.equal(r1.status, 200);
    const b1 = (await r1.json()) as any;
    assert.equal(b1.detectedActivity, 'receipt');
    assert.equal(b1.quotaRemaining, 1);
    assert.equal(b1.extractedFields.total, '1,250.00');
    assert.match(b1.privacyNote, /1 sensitive item/);

    const r2 = await fetch(`${baseUrl}/v1/action/execute`, {
      method: 'POST',
      headers,
      body: JSON.stringify({
        requestId: 'r2',
        chipId: 'draft_reply',
        userLocale: 'bn-BD',
        redactedText: 'Hey, are we meeting tomorrow?',
      }),
    });
    assert.equal(r2.status, 200);
    const b2 = (await r2.json()) as any;
    assert.equal(b2.quotaRemaining, 0);
    assert.equal(b2.modelUsed, 'gemini-3.5-flash-lite');

    // 3rd request hits 429 quota limit
    const r3 = await fetch(`${baseUrl}/v1/screen/analyze`, {
      method: 'POST',
      headers,
      body: JSON.stringify({ requestId: 'r3', redactedText: 'hello' }),
    });
    assert.equal(r3.status, 429);
  });

  it('routes pro deep actions to MODEL_DEEP and requires userConfirmed for workflows', async () => {
    const proHeaders = {
      'Content-Type': 'application/json',
      'X-Dev-User-Id': 'user-pro-1',
      'X-Dev-Tier': 'pro',
    };

    const execRes = await fetch(`${baseUrl}/v1/action/execute`, {
      method: 'POST',
      headers: proHeaders,
      body: JSON.stringify({
        requestId: 'p1',
        chipId: 'summarize',
        depth: 'deep',
        redactedText: 'Long article text here...',
      }),
    });
    assert.equal(execRes.status, 200);
    const execBody = (await execRes.json()) as any;
    assert.equal(execBody.modelUsed, 'gemini-3.8-flash');
    assert.equal(execBody.quotaRemaining, 8); // cost 2 for pro deep

    const wfDeny = await fetch(`${baseUrl}/v1/workflow/commit`, {
      method: 'POST',
      headers: proHeaders,
      body: JSON.stringify({
        requestId: 'w1',
        connector: 'google_sheets',
        userConfirmed: false,
        payload: { total: '100' },
      }),
    });
    assert.equal(wfDeny.status, 400);

    const wfOk = await fetch(`${baseUrl}/v1/workflow/commit`, {
      method: 'POST',
      headers: proHeaders,
      body: JSON.stringify({
        requestId: 'w2',
        connector: 'google_sheets',
        userConfirmed: true,
        payload: { merchant: 'Shwapno', total: '1250' },
      }),
    });
    assert.equal(wfOk.status, 202);
  });
});
