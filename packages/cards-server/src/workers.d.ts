// The few Workers APIs this package uses (the full type package clashes with the DOM types of the repository).
declare module 'cloudflare:workers' {
  export interface RoomSocket {
    send(message: string): void;
    close(code: number, reason: string): void;
    serializeAttachment(value: unknown): void;
    deserializeAttachment(): unknown;
  }
  export interface DurableObjectState {
    acceptWebSocket(socket: RoomSocket): void;
    getWebSockets(): RoomSocket[];
    setWebSocketAutoResponse(pair: object): void;
    blockConcurrencyWhile(callback: () => Promise<void>): Promise<void>;
    storage: {
      get(key: string): Promise<unknown>;
      put(key: string, value: unknown): Promise<void>;
      setAlarm(at: number): Promise<void>;
      deleteAlarm(): Promise<void>;
      deleteAll(): Promise<void>;
    };
  }
  export class DurableObject<Env> {
    protected ctx: DurableObjectState;
    protected env: Env;
    constructor(ctx: DurableObjectState, env: Env);
  }
}

declare const WebSocketRequestResponsePair: new (request: string, response: string) => object;

declare const WebSocketPair: new () => {
  0: WebSocket;
  1: import('cloudflare:workers').RoomSocket;
};
