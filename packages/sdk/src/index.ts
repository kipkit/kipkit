import { createBridgeHost, type BridgeChannel, type BridgeInit } from './bridge.ts';
import { createBrowserHost, type BrowserEnvironment } from './polyfill.ts';
import type { Host } from './types.ts';

export type * from './types.ts';
export { HostError } from './types.ts';

interface LauncherGlobals {
  __kipkit?: BridgeChannel;
  __kipkitInit?: BridgeInit;
}

/** The launcher bridge when it was injected for this origin, otherwise the browser polyfill. */
export function createHost(scope: object): Host {
  const { __kipkit: channel, __kipkitInit: init } = scope as LauncherGlobals;
  if (channel !== undefined && init !== undefined) {
    return createBridgeHost(channel, init, () => crypto.randomUUID());
  }
  return createBrowserHost(scope as BrowserEnvironment);
}

export const host: Host = createHost(globalThis);
