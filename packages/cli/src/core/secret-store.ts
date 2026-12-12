import { Entry } from '@napi-rs/keyring';

const SERVICE = 'kipkit';

/** Where private material lives: the OS keychain in production, memory in tests. */
export interface SecretStore {
  get(account: string): string | undefined;
  set(account: string, value: string): void;
  delete(account: string): void;
}

export function osSecretStore(): SecretStore {
  return {
    get: (account) => new Entry(SERVICE, account).getPassword() ?? undefined,
    set: (account, value) => {
      new Entry(SERVICE, account).setPassword(value);
    },
    delete: (account) => {
      new Entry(SERVICE, account).deletePassword();
    },
  };
}

export function memorySecretStore(): SecretStore {
  const values = new Map<string, string>();
  return {
    get: (account) => values.get(account),
    set: (account, value) => values.set(account, value),
    delete: (account) => values.delete(account),
  };
}
