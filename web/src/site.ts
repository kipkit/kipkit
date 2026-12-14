// Copy buttons, following the Modern Web Guidance copy-button pattern:
// Invoker Commands (command="--copy") with a click fallback, the Async
// Clipboard API, and one role="status" bubble for visible and spoken feedback.
// The build strips the types and serves this file as /site.js.

interface CommandEventLike extends Event {
  command: string;
  source: Element | null;
}

const timers = new WeakMap<HTMLButtonElement, number>();
let lastMessage = '';

function report(button: HTMLButtonElement, ok: boolean): void {
  const holder = button.closest<HTMLElement>('.copy');
  const tip = holder?.querySelector<HTMLElement>('.tip');
  if (!holder || !tip) return;
  clearTimeout(timers.get(button));
  button.removeAttribute('data-copied');
  button.removeAttribute('data-failed');
  let message = (ok ? holder.dataset.copiedText : holder.dataset.failedText) ?? '';
  // VoiceOver skips a message identical to the previous one.
  if (message === lastMessage) message += ' ';
  lastMessage = message;
  tip.textContent = '';
  button.setAttribute(ok ? 'data-copied' : 'data-failed', '');
  requestAnimationFrame(() => {
    tip.textContent = message;
  });
  timers.set(
    button,
    window.setTimeout(() => {
      button.removeAttribute('data-copied');
      button.removeAttribute('data-failed');
      tip.textContent = '';
    }, 2000),
  );
}

async function copy(button: HTMLButtonElement, target: HTMLElement): Promise<void> {
  const text = target.innerText.trim();
  if (!text) return;
  try {
    await navigator.clipboard.writeText(text);
    report(button, true);
  } catch {
    report(button, false);
  }
}

if ('CommandEvent' in window) {
  // `command` events do not bubble: listen in the capture phase.
  document.addEventListener(
    'command',
    (event) => {
      const { command, source } = event as CommandEventLike;
      if (
        command === '--copy' &&
        source instanceof HTMLButtonElement &&
        event.target instanceof HTMLElement
      ) {
        void copy(source, event.target);
      }
    },
    true,
  );
} else {
  document.addEventListener('click', (event) => {
    if (event.defaultPrevented || !(event.target instanceof Element)) return;
    const button = event.target.closest<HTMLButtonElement>('button[command="--copy"]');
    const target = button ? document.getElementById(button.getAttribute('commandfor') ?? '') : null;
    if (button && target) void copy(button, target);
  });
}
