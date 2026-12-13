import { host } from './index.ts';
import { HostError } from './types.ts';
import type { AuthRedirect } from './types.ts';

// docs/specs/sdk-api.md#sign-in
const STATE_BYTES = 32;
const VERIFIER_BYTES = 32;
const REDIRECT_PLACEHOLDER = '{redirect_uri}';
const RESERVED_PARAMS = new Set([
  'response_type',
  'client_id',
  'redirect_uri',
  'scope',
  'state',
  'code_challenge',
  'code_challenge_method',
]);

export interface SignInOptions {
  /** Give this or `issuer`. */
  authorizationEndpoint?: string;
  /** OIDC discovery: `{issuer}/.well-known/openid-configuration`. */
  issuer?: string;
  /** When given or discovered, the helper exchanges the code for tokens. */
  tokenEndpoint?: string;
  clientId: string;
  /** Only for providers that demand it from public clients; it is not secret. */
  clientSecret?: string;
  scopes?: string[];
  redirect?: Exclude<AuthRedirect, 'https'>;
  /** Extra authorize parameters (`prompt`, `login_hint`, `audience`…). */
  params?: Record<string, string>;
}

export interface SignInResult {
  code: string;
  codeVerifier: string;
  redirectUri: string;
  tokens?: Record<string, unknown>;
}

/** A provider error (`error` and `error_description`) or a response the helper refuses. */
export class OAuthError extends Error {
  readonly error: string;
  readonly description: string | undefined;

  constructor(error: string, description?: string) {
    super(description ?? error);
    this.name = 'OAuthError';
    this.error = error;
    this.description = description;
  }
}

interface Endpoints {
  authorizationEndpoint: string;
  tokenEndpoint: string | undefined;
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function base64url(bytes: Uint8Array): string {
  return btoa(String.fromCharCode(...bytes))
    .replaceAll('+', '-')
    .replaceAll('/', '_')
    .replaceAll('=', '');
}

function randomToken(byteCount: number): string {
  return base64url(crypto.getRandomValues(new Uint8Array(byteCount)));
}

/** PKCE S256 challenge. RFC 7636 section 4.2 */
export async function codeChallenge(verifier: string): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier));
  return base64url(new Uint8Array(digest));
}

function isHttpsUrl(text: string): boolean {
  try {
    return new URL(text).protocol === 'https:';
  } catch {
    return false;
  }
}

function requireHttps(text: string, name: string): string {
  if (!isHttpsUrl(text)) throw new HostError('E_INVALID_ARGUMENT', `${name} must be an https URL`);
  return text;
}

function optionalHttpsString(value: unknown, name: string): string | undefined {
  if (value === undefined) return undefined;
  if (typeof value !== 'string' || !isHttpsUrl(value)) {
    throw new OAuthError('invalid_response', `Discovery document has an invalid ${name}`);
  }
  return value;
}

const withoutTrailingSlashes = (text: string): string => text.replace(/\/+$/, '');

async function discover(
  issuer: string,
): Promise<Partial<Record<keyof Endpoints, string | undefined>>> {
  const base = withoutTrailingSlashes(requireHttps(issuer, 'issuer'));
  const response = await fetch(`${base}/.well-known/openid-configuration`);
  const document: unknown = await response.json().catch(() => undefined);
  if (!response.ok || !isRecord(document)) {
    throw new OAuthError('invalid_response', 'Discovery failed');
  }
  const documentIssuer = document['issuer'];
  if (typeof documentIssuer !== 'string' || withoutTrailingSlashes(documentIssuer) !== base) {
    throw new OAuthError('invalid_response', 'Discovery document is for another issuer');
  }
  return {
    authorizationEndpoint: optionalHttpsString(
      document['authorization_endpoint'],
      'authorization_endpoint',
    ),
    tokenEndpoint: optionalHttpsString(document['token_endpoint'], 'token_endpoint'),
  };
}

async function resolveEndpoints(options: SignInOptions): Promise<Endpoints> {
  const isComplete =
    options.authorizationEndpoint !== undefined && options.tokenEndpoint !== undefined;
  const discovered =
    options.issuer === undefined || isComplete ? {} : await discover(options.issuer);
  const authorizationEndpoint = options.authorizationEndpoint ?? discovered.authorizationEndpoint;
  if (authorizationEndpoint === undefined) {
    throw new HostError('E_INVALID_ARGUMENT', 'Give authorizationEndpoint or an issuer');
  }
  const tokenEndpoint = options.tokenEndpoint ?? discovered.tokenEndpoint;
  return {
    authorizationEndpoint: requireHttps(authorizationEndpoint, 'authorizationEndpoint'),
    tokenEndpoint:
      tokenEndpoint === undefined ? undefined : requireHttps(tokenEndpoint, 'tokenEndpoint'),
  };
}

/** The authorize URL with `{redirect_uri}` left for the host to fill in. */
export function buildAuthorizeUrl(request: {
  authorizationEndpoint: string;
  clientId: string;
  scopes?: string[];
  state: string;
  codeChallenge: string;
  params?: Record<string, string>;
}): string {
  const url = new URL(request.authorizationEndpoint);
  const query = url.searchParams;
  query.append('response_type', 'code');
  query.append('client_id', request.clientId);
  if (request.scopes && request.scopes.length > 0) query.append('scope', request.scopes.join(' '));
  query.append('state', request.state);
  query.append('code_challenge', request.codeChallenge);
  query.append('code_challenge_method', 'S256');
  for (const [name, value] of Object.entries(request.params ?? {})) {
    if (RESERVED_PARAMS.has(name)) {
      throw new HostError('E_INVALID_ARGUMENT', `params cannot set ${name}`);
    }
    query.append(name, value);
  }
  return `${url.origin}${url.pathname}?${query.toString()}&redirect_uri=${REDIRECT_PLACEHOLDER}`;
}

function toOAuthError(error: unknown, description: unknown): OAuthError | undefined {
  if (typeof error !== 'string') return undefined;
  return new OAuthError(error, typeof description === 'string' ? description : undefined);
}

/** SEC-RT-25: nothing is returned unless `state` is the one this call generated. */
function readCode(callbackUrl: string, expectedState: string): string {
  const query = new URL(callbackUrl).searchParams;
  if (query.get('state') !== expectedState) {
    throw new OAuthError('state_mismatch', 'The sign-in response does not match this request');
  }
  const providerError = toOAuthError(query.get('error'), query.get('error_description'));
  if (providerError) throw providerError;
  const code = query.get('code');
  if (!code) throw new OAuthError('invalid_response', 'The sign-in response has no code');
  return code;
}

async function exchangeCode(request: {
  tokenEndpoint: string;
  clientId: string;
  clientSecret?: string;
  code: string;
  codeVerifier: string;
  redirectUri: string;
}): Promise<Record<string, unknown>> {
  const body = new URLSearchParams({
    grant_type: 'authorization_code',
    code: request.code,
    redirect_uri: request.redirectUri,
    client_id: request.clientId,
    code_verifier: request.codeVerifier,
  });
  if (request.clientSecret !== undefined) body.append('client_secret', request.clientSecret);
  const response = await fetch(request.tokenEndpoint, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded', Accept: 'application/json' },
    body,
  });
  const tokens: unknown = await response.json().catch(() => undefined);
  if (!isRecord(tokens)) throw new OAuthError('invalid_response', 'Token response is not JSON');
  const providerError = toOAuthError(tokens['error'], tokens['error_description']);
  if (providerError) throw providerError;
  if (!response.ok) throw new OAuthError('invalid_response', 'Token request failed');
  return tokens;
}

/** Authorization code flow with PKCE through the system browser, for any OAuth 2.0 / OIDC provider. */
export async function signIn(options: SignInOptions): Promise<SignInResult> {
  const endpoints = await resolveEndpoints(options);
  const state = randomToken(STATE_BYTES);
  const codeVerifier = randomToken(VERIFIER_BYTES);
  const url = buildAuthorizeUrl({
    authorizationEndpoint: endpoints.authorizationEndpoint,
    clientId: options.clientId,
    ...(options.scopes === undefined ? {} : { scopes: options.scopes }),
    state,
    codeChallenge: await codeChallenge(codeVerifier),
    ...(options.params === undefined ? {} : { params: options.params }),
  });
  const { callbackUrl, redirectUri } = await host.auth.open({
    url,
    redirect: options.redirect ?? 'loopback',
  });
  const code = readCode(callbackUrl, state);
  if (endpoints.tokenEndpoint === undefined) return { code, codeVerifier, redirectUri };
  const tokens = await exchangeCode({
    tokenEndpoint: endpoints.tokenEndpoint,
    clientId: options.clientId,
    ...(options.clientSecret === undefined ? {} : { clientSecret: options.clientSecret }),
    code,
    codeVerifier,
    redirectUri,
  });
  return { code, codeVerifier, redirectUri, tokens };
}
