// Generated from docs/schemas by `pnpm generate`. Do not edit.

export type Path = string;

/**
 * Manifest of a .kip package. See docs/specs/package-format.md. Semantic rules (paths exist, tasks require background, minimum task interval) are validated separately.
 */
export interface Manifest {
  $schema?: string;
  manifestVersion: 1;
  id: string;
  name: string;
  description?: string;
  version: string;
  author: {
    name: string;
    url?: string;
  };
  icon: Path;
  entry?: string;
  minHostApi: number;
  permissions?: (
    | 'notifications'
    | 'notifications.exact'
    | 'background'
    | 'secrets'
    | 'files.read'
    | 'files.write'
    | 'clipboard.write'
    | 'auth'
  )[];
  network?: {
    /**
     * @maxItems 32
     */
    connect?: string[];
    lan?: boolean;
  };
  /**
   * @maxItems 5
   */
  tasks?: {
    id: string;
    script: Path;
    every: string;
    at?: string;
    requiresNetwork?: boolean;
  }[];
  [k: string]: unknown;
}
