import { describe, expect, it } from 'vitest';
import {
  createBridgeHost,
  createEventHub,
  parseEvent,
  parseReply,
  type BridgeChannel,
} from '../src/bridge.ts';
import { HostError } from '../src/types.ts';

function fakeChannel() {
  const sent: unknown[] = [];
  const channel: BridgeChannel = {
    postMessage: (message) => sent.push(JSON.parse(message)),
    onmessage: null,
  };
  const reply = (message: unknown) => channel.onmessage?.({ data: JSON.stringify(message) });
  return { channel, sent, reply };
}

const init = {
  apiVersion: 1,
  runtime: 'android' as const,
  app: { id: 'dev.example.app', version: '1.0.0', name: 'App' },
  capabilities: ['storage' as const, 'notify' as const],
};

describe('bridge messages', () => {
  it.each([
    ['not a string', 42],
    ['not JSON', '{'],
    ['wrong protocol version', JSON.stringify({ v: 2, id: 'a', ok: true })],
    ['missing id', JSON.stringify({ v: 1, ok: true })],
    [
      'unknown error code',
      JSON.stringify({ v: 1, id: 'a', ok: false, e: { code: 'E_HACK', message: 'x' } }),
    ],
    [
      'error without message',
      JSON.stringify({ v: 1, id: 'a', ok: false, e: { code: 'E_INTERNAL' } }),
    ],
  ])('ignores a malformed reply: %s', (_, data) => {
    expect(parseReply(data)).toBeUndefined();
  });

  it('sends a versioned request and resolves with the matching reply', async () => {
    const { channel, sent, reply } = fakeChannel();
    const host = createBridgeHost(channel, init, () => 'req-1');
    const pending = host.schedule({ id: 'workout', at: 1765652400000, title: 'Workout' });
    expect(sent).toEqual([
      {
        v: 1,
        id: 'req-1',
        m: 'schedule',
        p: { id: 'workout', at: 1765652400000, title: 'Workout' },
      },
    ]);
    reply({ v: 1, id: 'other', ok: true, r: { exact: true } });
    reply({ v: 1, id: 'req-1', ok: true, r: { exact: false } });
    await expect(pending).resolves.toEqual({ exact: false });
  });

  it('rejects with HostError and the host error code', async () => {
    const { channel, reply } = fakeChannel();
    const host = createBridgeHost(channel, init, () => 'req-2');
    const pending = host.notify({ title: 'Hi' });
    reply({
      v: 1,
      id: 'req-2',
      ok: false,
      e: { code: 'E_PERMISSION_DENIED', message: 'not granted' },
    });
    await expect(pending).rejects.toEqual(new HostError('E_PERMISSION_DENIED', 'not granted'));
  });

  it('answers has() from the injected capabilities only', () => {
    const host = createBridgeHost(fakeChannel().channel, init, () => 'id');
    expect([host.has('notify'), host.has('schedule')]).toEqual([true, false]);
  });
});

describe('host.auth', () => {
  const authInit = { ...init, capabilities: ['auth' as const] };
  const url = 'https://accounts.example.com/authorize?redirect_uri={redirect_uri}';

  it('sends auth.open and resolves with the callback', async () => {
    const { channel, sent, reply } = fakeChannel();
    const host = createBridgeHost(channel, authInit, () => 'req-3');
    const pending = host.auth.open({ url, redirect: 'scheme', timeoutSeconds: 60 });
    expect(sent).toEqual([
      { v: 1, id: 'req-3', m: 'auth.open', p: { url, redirect: 'scheme', timeoutSeconds: 60 } },
    ]);
    const result = {
      callbackUrl: 'dev.kipkit.launcher:/auth/callback?code=x',
      redirectUri: 'dev.kipkit.launcher:/auth/callback',
    };
    reply({ v: 1, id: 'req-3', ok: true, r: result });
    await expect(pending).resolves.toEqual(result);
    expect(host.has('auth')).toBe(true);
  });

  it.each([
    ['http', { url: 'http://accounts.example.com/a' }],
    ['not a URL', { url: 'accounts.example.com' }],
    ['javascript', { url: 'javascript:alert(1)' }],
    ['user info', { url: 'https://user:pw@accounts.example.com/a' }],
    ['over 8 KiB', { url: `https://accounts.example.com/?${'a'.repeat(8192)}` }],
    ['unknown redirect', { url, redirect: 'custom' as 'scheme' }],
    ['timeout too short', { url, timeoutSeconds: 29 }],
    ['timeout too long', { url, timeoutSeconds: 601 }],
    ['fractional timeout', { url, timeoutSeconds: 60.5 }],
  ])('rejects %s with E_INVALID_ARGUMENT without calling the host', async (_, options) => {
    const { channel, sent } = fakeChannel();
    const host = createBridgeHost(channel, authInit, () => 'id');
    await expect(host.auth.open(options)).rejects.toMatchObject({ code: 'E_INVALID_ARGUMENT' });
    expect(sent).toEqual([]);
  });

  it('passes the host rejection through', async () => {
    const { channel, reply } = fakeChannel();
    const host = createBridgeHost(channel, init, () => 'req-4');
    const pending = host.auth.open({ url });
    reply({ v: 1, id: 'req-4', ok: false, e: { code: 'E_CANCELLED', message: 'closed' } });
    await expect(pending).rejects.toMatchObject({ code: 'E_CANCELLED' });
  });
});

describe('lifecycle events', () => {
  it('delivers resume and pause to subscribers until they unsubscribe', () => {
    const { channel, reply } = fakeChannel();
    const host = createBridgeHost(channel, init, () => 'req');
    const seen: string[] = [];
    const off = host.on('resume', () => seen.push('resume'));
    host.on('pause', () => seen.push('pause'));
    reply({ v: 1, ev: 'resume' });
    reply({ v: 1, ev: 'pause' });
    off();
    reply({ v: 1, ev: 'resume' });
    expect(seen).toEqual(['resume', 'pause']);
  });

  it.each([
    ['unknown event', JSON.stringify({ v: 1, ev: 'boot' })],
    ['wrong version', JSON.stringify({ v: 2, ev: 'resume' })],
    ['a reply with ev', JSON.stringify({ v: 1, id: 'x', ev: 'resume', ok: true })],
    ['not JSON', '{'],
  ])('ignores %s', (_, data) => {
    expect(parseEvent(data)).toBeUndefined();
  });

  it('keeps calling the other subscribers when one throws', () => {
    const hub = createEventHub();
    const seen: string[] = [];
    hub.on('resume', () => {
      throw new Error('boom');
    });
    hub.on('resume', () => seen.push('second'));
    const microtasks: unknown[] = [];
    const original = globalThis.queueMicrotask;
    globalThis.queueMicrotask = (task) => microtasks.push(task);
    try {
      hub.emit('resume');
    } finally {
      globalThis.queueMicrotask = original;
    }
    expect(seen).toEqual(['second']);
    expect(microtasks).toHaveLength(1);
  });
});
