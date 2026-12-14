import { host } from './index.js';
import { HostError } from './types.js';
                                               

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

                                
                               
                                 
                                                                     
                  
                                                                            
                         
                   
                                                                                 
                        
                    
                                            
                                                                          
                                  
 

                               
               
                       
                      
                                   
 

/** A provider error (`error` and `error_description`) or a response the helper refuses. */
export class OAuthError extends Error {
           error        ;
           description                    ;

  constructor(error        , description         ) {
    super(description ?? error);
    this.name = 'OAuthError';
    this.error = error;
    this.description = description;
  }
}

                     
                                
                                    
 

function isRecord(value         )                                   {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function base64url(bytes            )         {
  return btoa(String.fromCharCode(...bytes))
    .replaceAll('+', '-')
    .replaceAll('/', '_')
    .replaceAll('=', '');
}

function randomToken(byteCount        )         {
  return base64url(crypto.getRandomValues(new Uint8Array(byteCount)));
}

/** PKCE S256 challenge. RFC 7636 section 4.2 */
export async function codeChallenge(verifier        )                  {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier));
  return base64url(new Uint8Array(digest));
}

function isHttpsUrl(text        )          {
  try {
    return new URL(text).protocol === 'https:';
  } catch {
    return false;
  }
}

function requireHttps(text        , name        )         {
  if (!isHttpsUrl(text)) throw new HostError('E_INVALID_ARGUMENT', `${name} must be an https URL`);
  return text;
}

function optionalHttpsString(value         , name        )                     {
  if (value === undefined) return undefined;
  if (typeof value !== 'string' || !isHttpsUrl(value)) {
    throw new OAuthError('invalid_response', `Discovery document has an invalid ${name}`);
  }
  return value;
}

const withoutTrailingSlashes = (text        )         => text.replace(/\/+$/, '');

async function discover(
  issuer        ,
)                                                                {
  const base = withoutTrailingSlashes(requireHttps(issuer, 'issuer'));
  const response = await fetch(`${base}/.well-known/openid-configuration`);
  const document          = await response.json().catch(() => undefined);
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

async function resolveEndpoints(options               )                     {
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
export function buildAuthorizeUrl(request   
                                
                   
                    
                
                        
                                  
 )         {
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

function toOAuthError(error         , description         )                         {
  if (typeof error !== 'string') return undefined;
  return new OAuthError(error, typeof description === 'string' ? description : undefined);
}

/** SEC-RT-25: nothing is returned unless `state` is the one this call generated. */
function readCode(callbackUrl        , expectedState        )         {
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

async function exchangeCode(request   
                        
                   
                        
               
                       
                      
 )                                   {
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
  const tokens          = await response.json().catch(() => undefined);
  if (!isRecord(tokens)) throw new OAuthError('invalid_response', 'Token response is not JSON');
  const providerError = toOAuthError(tokens['error'], tokens['error_description']);
  if (providerError) throw providerError;
  if (!response.ok) throw new OAuthError('invalid_response', 'Token request failed');
  return tokens;
}

/** Authorization code flow with PKCE through the system browser, for any OAuth 2.0 / OIDC provider. */
export async function signIn(options               )                        {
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
