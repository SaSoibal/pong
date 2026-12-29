import type { AuthContext, QuotaResponse } from './types.ts';

export interface QuotaConfig {
  freeDaily: number;
  proDaily: number;
}

interface QuotaBucket {
  dayKey: string;
  used: number;
}

export class QuotaExceededError extends Error {
  statusCode = 429;
  quota: QuotaResponse;
  constructor(quota: QuotaResponse) {
    super('Daily quota exceeded. Upgrade to Pro or wait until UTC midnight reset.');
    this.quota = quota;
  }
}

export class QuotaStore {
  private buckets = new Map<string, QuotaBucket>();
  private config: QuotaConfig;
  private models: { fast: string; deep: string; live: string };

  constructor(
    config: QuotaConfig,
    models: { fast: string; deep: string; live: string },
  ) {
    this.config = config;
    this.models = models;
  }

  private todayUtc(): string {
    return new Date().toISOString().slice(0, 10);
  }

  private nextResetUtc(): string {
    const d = new Date();
    d.setUTCHours(24, 0, 0, 0);
    return d.toISOString();
  }

  private limitFor(tier: AuthContext['tier']): number {
    return tier === 'pro' ? this.config.proDaily : this.config.freeDaily;
  }

  getQuota(auth: AuthContext): QuotaResponse {
    const day = this.todayUtc();
    const bucket = this.buckets.get(auth.userId);
    const used = bucket && bucket.dayKey === day ? bucket.used : 0;
    const limit = this.limitFor(auth.tier);
    return {
      userId: auth.userId,
      tier: auth.tier,
      limitDaily: limit,
      usedToday: used,
      remainingToday: Math.max(0, limit - used),
      resetAtUtc: this.nextResetUtc(),
      models: this.models,
    };
  }

  consume(auth: AuthContext, cost = 1): QuotaResponse {
    const day = this.todayUtc();
    const current = this.buckets.get(auth.userId);
    const used = current && current.dayKey === day ? current.used : 0;
    const limit = this.limitFor(auth.tier);

    if (used + cost > limit) {
      throw new QuotaExceededError(this.getQuota(auth));
    }

    this.buckets.set(auth.userId, { dayKey: day, used: used + cost });
    return this.getQuota(auth);
  }
}
