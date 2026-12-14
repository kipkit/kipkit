// Generated from docs/schemas by `pnpm generate`. Do not edit.
import type { Manifest } from './manifest.ts';

/**
 * Content of {base}/apps/{code}.json. See docs/specs/registry-protocol.md.
 */
export interface RegistryApp {
  protocol: 1;
  code: string;
  manifest: Manifest;
  size: number;
  sha256: string;
  packageUrl: string;
  iconUrl?: string;
  /**
   * false keeps the app out of {base}/apps.json; absent means listed
   */
  listed?: boolean;
  signature: {
    v: 1;
    alg: 'ed25519';
    publicKey: string;
    digest: string;
    sig: string;
  };
  publishedAt: string;
  webUrl?: string;
  [k: string]: unknown;
}
