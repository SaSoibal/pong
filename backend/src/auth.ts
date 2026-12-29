import type { AuthContext } from './types.ts';

export interface AuthConfig {
  devMode: boolean;
  requireAppCheck: boolean;
}

export class AuthError extends Error {
  statusCode: number;
  constructor(message: string, statusCode = 401) {
    super(message);
    this.statusCode = statusCode;
  }
}

/**
 * Verifies caller identity and Firebase App Check token.
 * In DEV_MODE=true, accepts `x-dev-user-id` (and optional `x-dev-tier`).
 * In production, replace token decoding with firebase-admin / JWKS verification
 * (so no forged JWTs are ever accepted).
 */
export function authenticateRequest(
  headers: Record<string, string | string[] | undefined>,
  config: AuthConfig,
): AuthContext {
  const authHeader = headerValue(headers['authorization']);
  const appCheckHeader = headerValue(headers['x-firebase-appcheck']);
  const devUserId = headerValue(headers['x-dev-user-id']);
  const devTier = headerValue(headers['x-dev-tier']);

  if (config.devMode && devUserId) {
    return {
      userId: devUserId.trim().slice(0, 128),
      tier: devTier === 'pro' ? 'pro' : 'free',
    };
  }

  if (!authHeader || !authHeader.startsWith('Bearer ')) {
    throw new AuthError('Missing Bearer Firebase ID token.', 401);
  }

  if (config.requireAppCheck && !appCheckHeader) {
    throw new AuthError('Missing X-Firebase-AppCheck header.', 403);
  }

  const token = authHeader.slice('Bearer '.length).trim();
  if (token.length < 20) {
    throw new AuthError('Invalid Firebase ID token.', 401);
  }

  // Production hook: verify JWT signature via Google Secure Token JWKS
  // https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com
  throw new AuthError(
    'Production JWT verification not yet configured with FIREBASE_PROJECT_ID.',
    501,
  );
}

function headerValue(val: string | string[] | undefined): string | undefined {
  if (Array.isArray(val)) return val[0];
  return val;
}
