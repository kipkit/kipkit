// Generated from docs/schemas by `pnpm generate`. Do not edit.

/**
 * Content of {base}/apps.json: the apps a registry lists for browsing. See docs/specs/registry-protocol.md.
 */
export interface RegistryCatalog {
  protocol: 1;
  /**
   * @maxItems 1000
   */
  apps: {
    code: string;
    id: string;
    name: string;
    version: string;
    description?: string;
    iconUrl?: string;
    [k: string]: unknown;
  }[];
  [k: string]: unknown;
}
