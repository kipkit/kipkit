import { HostError, type AuthOpenOptions, type AuthRedirect } from './types.ts';

// docs/specs/sdk-api.md#sign-in
const MAX_URL_LENGTH = 8 * 1024;
const MIN_TIMEOUT_SECONDS = 30;
const MAX_TIMEOUT_SECONDS = 600;
const REDIRECT_KINDS: readonly AuthRedirect[] = ['loopback', 'scheme', 'https'];

function invalid(message: string): HostError {
  return new HostError('E_INVALID_ARGUMENT', message);
}

function parseUrl(text: string): URL | undefined {
  try {
    return new URL(text);
  } catch {
    return undefined;
  }
}

/** Mirrors the host's checks so mistakes fail early; the host stays authoritative. */
export function checkAuthOptions(options: AuthOpenOptions): void {
  if (typeof options.url !== 'string' || options.url.length > MAX_URL_LENGTH) {
    throw invalid('url must be a string of at most 8 KiB');
  }
  const url = parseUrl(options.url);
  if (url?.protocol !== 'https:') throw invalid('url must be an absolute https URL');
  if (url.username !== '' || url.password !== '') throw invalid('url must not contain user info');
  if (options.redirect !== undefined && !REDIRECT_KINDS.includes(options.redirect)) {
    throw invalid('redirect must be loopback, scheme or https');
  }
  const timeout = options.timeoutSeconds;
  if (
    timeout !== undefined &&
    !(Number.isInteger(timeout) && timeout >= MIN_TIMEOUT_SECONDS && timeout <= MAX_TIMEOUT_SECONDS)
  ) {
    throw invalid('timeoutSeconds must be an integer from 30 to 600');
  }
}
