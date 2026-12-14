import { createBridgeHost,                                     } from './bridge.js';
import { createBrowserHost,                         } from './polyfill.js';
                                       

                                
export { HostError } from './types.js';

                           
                           
                            
 

/** The launcher bridge when it was injected for this origin, otherwise the browser polyfill. */
export function createHost(scope        )       {
  const { __kipkit: channel, __kipkitInit: init } = scope                   ;
  if (channel !== undefined && init !== undefined) {
    return createBridgeHost(channel, init, () => crypto.randomUUID());
  }
  return createBrowserHost(scope                      );
}

export const host       = createHost(globalThis);
