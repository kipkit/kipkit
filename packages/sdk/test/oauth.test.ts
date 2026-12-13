import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const open = vi.hoisted(() => vi.fn());
vi.mock('../src/index.ts', () => ({ host: { auth: { open } } }));

const { OAuthError, buildAuthorizeUrl, codeChallenge, signIn } = await import('../src/oauth.ts');

const AUTHORIZE = 'https://accounts.example.com/authorize';
const TOKEN = 'https://accounts.example.com/token';
const REDIRECT_URI = 'http://127.0.0.1:41234/';

const fetchMock = vi.fn<typeof fetch>();

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status });
}

function openedUrl(): URL {
  const [call] = open.mock.calls;
  return new URL((call?.[0] as { url: string }).url.replace('{redirect_uri}', 'PLACEHOLDER'));
}

function answerWith(query: (state: string) => string): void {
  open.mockImplementation(({ url }: { url: string }) => {
    const state = new URL(url).searchParams.get('state') ?? '';
    return Promise.resolve({
      callbackUrl: `${REDIRECT_URI}?${query(state)}`,
      redirectUri: REDIRECT_URI,
    });
  });
}

beforeEach(() => {
  vi.stubGlobal('fetch', fetchMock);
});

afterEach(() => {
  open.mockReset();
  fetchMock.mockReset();
  vi.unstubAllGlobals();
});

describe('PKCE', () => {
  it('computes the S256 challenge of the RFC 7636 appendix B verifier', async () => {
    expect(await codeChallenge('dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk')).toBe(
      'E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM',
    );
  });
});

describe('authorize URL', () => {
  const request = {
    authorizationEndpoint: `${AUTHORIZE}?tenant=a b`,
    clientId: 'client 1',
    scopes: ['openid', 'email'],
    state: 'st',
    codeChallenge: 'ch',
  };

  it('keeps the redirect placeholder literal and sets the code flow parameters', () => {
    const url = buildAuthorizeUrl(request);
    expect(url.endsWith('&redirect_uri={redirect_uri}')).toBe(true);
    const query = new URL(url).searchParams;
    expect(Object.fromEntries(query)).toEqual({
      tenant: 'a b',
      response_type: 'code',
      client_id: 'client 1',
      scope: 'openid email',
      state: 'st',
      code_challenge: 'ch',
      code_challenge_method: 'S256',
      redirect_uri: '{redirect_uri}',
    });
  });

  it('merges extra parameters and percent-encodes their values', () => {
    const url = buildAuthorizeUrl({
      ...request,
      params: { prompt: 'select_account', login_hint: 'a&b=c@x.io' },
    });
    expect(new URL(url).searchParams.get('login_hint')).toBe('a&b=c@x.io');
    expect(url).toContain('login_hint=a%26b%3Dc%40x.io');
    expect(url).toContain('prompt=select_account');
  });

  it.each(['state', 'redirect_uri', 'code_challenge', 'client_id'])(
    'rejects extra parameters that override %s',
    (name) => {
      expect(() => buildAuthorizeUrl({ ...request, params: { [name]: 'x' } })).toThrow(
        expect.objectContaining({ code: 'E_INVALID_ARGUMENT' }),
      );
    },
  );

  it('omits scope when there are none', () => {
    const url = buildAuthorizeUrl({ ...request, scopes: [] });
    expect(new URL(url).searchParams.has('scope')).toBe(false);
  });
});

describe('signIn', () => {
  it('SEC-RT-25: rejects a callback whose state differs and returns no code', async () => {
    answerWith(() => 'code=stolen&state=other');
    await expect(signIn({ authorizationEndpoint: AUTHORIZE, clientId: 'c' })).rejects.toMatchObject(
      {
        error: 'state_mismatch',
      },
    );
  });

  it('SEC-RT-25: rejects a callback without state', async () => {
    answerWith(() => 'code=stolen');
    await expect(
      signIn({ authorizationEndpoint: AUTHORIZE, clientId: 'c' }),
    ).rejects.toBeInstanceOf(OAuthError);
  });

  it('maps a provider error to OAuthError', async () => {
    answerWith((state) => `error=access_denied&error_description=No%20thanks&state=${state}`);
    await expect(signIn({ authorizationEndpoint: AUTHORIZE, clientId: 'c' })).rejects.toMatchObject(
      {
        error: 'access_denied',
        description: 'No thanks',
      },
    );
  });

  it('rejects a callback with neither code nor error', async () => {
    answerWith((state) => `state=${state}`);
    await expect(signIn({ authorizationEndpoint: AUTHORIZE, clientId: 'c' })).rejects.toMatchObject(
      {
        error: 'invalid_response',
      },
    );
  });

  it('opens the system browser with fresh state and verifier, and returns the code', async () => {
    answerWith((state) => `code=abc&state=${state}`);
    const result = await signIn({
      authorizationEndpoint: AUTHORIZE,
      clientId: 'c',
      redirect: 'scheme',
    });
    expect(open).toHaveBeenCalledWith(expect.objectContaining({ redirect: 'scheme' }));
    const query = openedUrl().searchParams;
    expect(query.get('state')?.length).toBeGreaterThanOrEqual(43);
    expect(query.get('code_challenge')).toBe(await codeChallenge(result.codeVerifier));
    expect(result).toEqual({
      code: 'abc',
      codeVerifier: result.codeVerifier,
      redirectUri: REDIRECT_URI,
    });
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('defaults to the loopback redirect', async () => {
    answerWith((state) => `code=abc&state=${state}`);
    await signIn({ authorizationEndpoint: AUTHORIZE, clientId: 'c' });
    expect(open).toHaveBeenCalledWith(expect.objectContaining({ redirect: 'loopback' }));
  });

  it('rejects a non-https authorization endpoint before opening anything', async () => {
    await expect(
      signIn({ authorizationEndpoint: 'http://accounts.example.com/authorize', clientId: 'c' }),
    ).rejects.toMatchObject({ code: 'E_INVALID_ARGUMENT' });
    expect(open).not.toHaveBeenCalled();
  });

  it('needs an authorization endpoint or an issuer', async () => {
    await expect(signIn({ clientId: 'c' })).rejects.toMatchObject({ code: 'E_INVALID_ARGUMENT' });
  });
});

describe('token exchange', () => {
  it('posts the code with the verifier and the redirect URI the host used', async () => {
    answerWith((state) => `code=abc&state=${state}`);
    fetchMock.mockResolvedValue(jsonResponse({ access_token: 'at', id_token: 'id' }));
    const result = await signIn({
      authorizationEndpoint: AUTHORIZE,
      tokenEndpoint: TOKEN,
      clientId: 'c',
      clientSecret: 's',
    });
    const [url, init] = fetchMock.mock.calls[0] ?? [];
    expect(url).toBe(TOKEN);
    expect(init?.method).toBe('POST');
    expect(new Headers(init?.headers).get('content-type')).toBe(
      'application/x-www-form-urlencoded',
    );
    expect(Object.fromEntries(init?.body as URLSearchParams)).toEqual({
      grant_type: 'authorization_code',
      code: 'abc',
      redirect_uri: REDIRECT_URI,
      client_id: 'c',
      code_verifier: result.codeVerifier,
      client_secret: 's',
    });
    expect(result.tokens).toEqual({ access_token: 'at', id_token: 'id' });
  });

  it('leaves client_secret out when none is given', async () => {
    answerWith((state) => `code=abc&state=${state}`);
    fetchMock.mockResolvedValue(jsonResponse({ access_token: 'at' }));
    await signIn({ authorizationEndpoint: AUTHORIZE, tokenEndpoint: TOKEN, clientId: 'c' });
    expect((fetchMock.mock.calls[0]?.[1]?.body as URLSearchParams).has('client_secret')).toBe(
      false,
    );
  });

  it('maps a token endpoint error to OAuthError', async () => {
    answerWith((state) => `code=abc&state=${state}`);
    fetchMock.mockResolvedValue(
      jsonResponse({ error: 'invalid_grant', error_description: 'Expired' }, 400),
    );
    await expect(
      signIn({ authorizationEndpoint: AUTHORIZE, tokenEndpoint: TOKEN, clientId: 'c' }),
    ).rejects.toMatchObject({ error: 'invalid_grant', description: 'Expired' });
  });

  it('rejects a token response that is not JSON', async () => {
    answerWith((state) => `code=abc&state=${state}`);
    fetchMock.mockResolvedValue(new Response('<html>', { status: 502 }));
    await expect(
      signIn({ authorizationEndpoint: AUTHORIZE, tokenEndpoint: TOKEN, clientId: 'c' }),
    ).rejects.toMatchObject({ error: 'invalid_response' });
  });
});

describe('OIDC discovery', () => {
  const issuer = 'https://login.example.com/realm';
  const discovered = (document: Record<string, unknown>) =>
    fetchMock.mockResolvedValueOnce(jsonResponse({ issuer, ...document }));

  it('reads the endpoints from the issuer and exchanges the code', async () => {
    answerWith((state) => `code=abc&state=${state}`);
    discovered({ authorization_endpoint: AUTHORIZE, token_endpoint: TOKEN });
    fetchMock.mockResolvedValueOnce(jsonResponse({ access_token: 'at' }));
    const result = await signIn({ issuer: `${issuer}/`, clientId: 'c' });
    expect(fetchMock.mock.calls[0]?.[0]).toBe(`${issuer}/.well-known/openid-configuration`);
    expect(openedUrl().origin + openedUrl().pathname).toBe(AUTHORIZE);
    expect(result.tokens).toEqual({ access_token: 'at' });
  });

  it.each([
    [
      'authorization_endpoint',
      { authorization_endpoint: 'http://a.example.com/a', token_endpoint: TOKEN },
    ],
    [
      'token_endpoint',
      { authorization_endpoint: AUTHORIZE, token_endpoint: 'http://a.example.com/t' },
    ],
    ['javascript endpoint', { authorization_endpoint: 'javascript:alert(1)' }],
  ])('rejects a discovered non-https %s', async (_, document) => {
    discovered(document);
    await expect(signIn({ issuer, clientId: 'c' })).rejects.toMatchObject({
      error: 'invalid_response',
    });
    expect(open).not.toHaveBeenCalled();
  });

  it('rejects a document that belongs to another issuer', async () => {
    fetchMock.mockResolvedValueOnce(
      jsonResponse({ issuer: 'https://evil.example.com', authorization_endpoint: AUTHORIZE }),
    );
    await expect(signIn({ issuer, clientId: 'c' })).rejects.toMatchObject({
      error: 'invalid_response',
    });
  });

  it('rejects a document without an authorization endpoint', async () => {
    discovered({ token_endpoint: TOKEN });
    await expect(signIn({ issuer, clientId: 'c' })).rejects.toMatchObject({
      code: 'E_INVALID_ARGUMENT',
    });
  });

  it('does not fetch discovery when both endpoints are given', async () => {
    answerWith((state) => `code=abc&state=${state}`);
    fetchMock.mockResolvedValue(jsonResponse({ access_token: 'at' }));
    await signIn({ issuer, authorizationEndpoint: AUTHORIZE, tokenEndpoint: TOKEN, clientId: 'c' });
    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(fetchMock.mock.calls[0]?.[0]).toBe(TOKEN);
  });
});
