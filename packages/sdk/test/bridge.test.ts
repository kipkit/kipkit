import { describe, expect, it } from 'vitest';
import { createBridgeHost, parseReply, type BridgeChannel } from '../src/bridge.ts';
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
