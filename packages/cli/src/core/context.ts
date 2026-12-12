import { defaultConfigDir } from './config.ts';
import { osSecretStore, type SecretStore } from './secret-store.ts';

/** External systems the core talks to, injected so tests can use fakes. */
export interface CoreContext {
  configDir: string;
  secrets: SecretStore;
}

export function defaultContext(): CoreContext {
  return { configDir: defaultConfigDir(), secrets: osSecretStore() };
}
