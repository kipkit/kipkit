// Sound (synthesised, no files), vibration and motion.
const still = matchMedia('(prefers-reduced-motion: reduce)');
const layer = document.getElementById('fx');
let audio = null;
let muted = false;

export const calm = () => still.matches || document.hidden;
export const wait = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

export function setMuted(value) {
  muted = value;
}

/** Browsers only allow sound after a tap: call this from one. */
export function unlockAudio() {
  audio ??= new AudioContext();
  if (audio.state !== 'running') audio.resume().catch(() => {}); // refused until a real tap
}

function tone(freq, at, length, { type = 'triangle', gain = 0.16, to = freq } = {}) {
  const start = audio.currentTime + at;
  const osc = audio.createOscillator();
  const vol = audio.createGain();
  osc.type = type;
  osc.frequency.setValueAtTime(freq, start);
  osc.frequency.exponentialRampToValueAtTime(to, start + length);
  vol.gain.setValueAtTime(0.0001, start);
  vol.gain.exponentialRampToValueAtTime(gain, start + 0.012);
  vol.gain.exponentialRampToValueAtTime(0.0001, start + length);
  osc.connect(vol).connect(audio.destination);
  osc.start(start);
  osc.stop(start + length + 0.02);
}

function noise(at, length, freq, gain = 0.25) {
  const start = audio.currentTime + at;
  const buffer = audio.createBuffer(1, Math.ceil(audio.sampleRate * length), audio.sampleRate);
  const data = buffer.getChannelData(0);
  for (let i = 0; i < data.length; i++)
    data[i] = (Math.random() * 2 - 1) * (1 - i / data.length) ** 2;
  const source = audio.createBufferSource();
  source.buffer = buffer;
  const filter = audio.createBiquadFilter();
  filter.type = 'bandpass';
  filter.frequency.value = freq;
  const vol = audio.createGain();
  vol.gain.value = gain;
  source.connect(filter).connect(vol).connect(audio.destination);
  source.start(start);
}

const SOUNDS = {
  land: () => (noise(0, 0.09, 1400, 0.5), tone(150, 0, 0.09, { to: 80, gain: 0.25 })),
  draw: () => noise(0, 0.13, 2600, 0.3),
  turn: () => (tone(523, 0, 0.12), tone(784, 0.09, 0.2)),
  // each +2 on the pile sounds higher than the one before
  stack: (n) => {
    const base = 196 * 2 ** (Math.min(n, 12) / 6);
    [1, 1.26, 1.5].forEach((k, i) =>
      tone(base * k, i * 0.06, 0.22, { type: 'square', gain: 0.09 }),
    );
  },
  slam: () => (
    tone(110, 0, 0.45, { type: 'sawtooth', to: 40, gain: 0.25 }),
    noise(0, 0.25, 500, 0.6)
  ),
  skip: () => tone(620, 0, 0.22, { type: 'square', to: 210, gain: 0.08 }),
  reverse: () => (tone(300, 0, 0.16, { to: 700 }), tone(700, 0.15, 0.18, { to: 300 })),
  wild: () => [392, 494, 587, 784].forEach((f, i) => tone(f, i * 0.05, 0.25)),
  call: () => (
    tone(659, 0, 0.12, { type: 'square', gain: 0.1 }),
    tone(988, 0.11, 0.3, { type: 'square', gain: 0.1 })
  ),
  alarm: () => [0, 0.14, 0.28].forEach((at) => tone(880, at, 0.09, { type: 'square', gain: 0.1 })),
  caught: () =>
    [440, 370, 294, 196].forEach((f, i) => tone(f, i * 0.1, 0.2, { type: 'sawtooth', gain: 0.1 })),
  no: () => tone(180, 0, 0.12, { type: 'square', gain: 0.07 }),
  win: () =>
    [523, 659, 784, 1047, 784, 1047].forEach((f, i) => tone(f, i * 0.11, 0.35, { gain: 0.2 })),
  lose: () => [392, 330, 262].forEach((f, i) => tone(f, i * 0.18, 0.35)),
};

export function sound(name, value) {
  if (muted || audio?.state !== 'running' || document.hidden) return;
  SOUNDS[name](value);
}

export function buzz(pattern) {
  if (!muted) navigator.vibrate?.(pattern);
}

const centre = (rect) => [rect.left + rect.width / 2, rect.top + rect.height / 2];

/** Throws a card over the table. `faceDown`: it starts face down and turns over on the way. */
export async function fly(el, from, to, { ms = 300, spin = 0, scale = 1, faceDown = false } = {}) {
  if (calm()) return;
  const [x0, y0] = centre(from);
  const [x1, y1] = centre(to);
  el.classList.add('flying');
  el.classList.toggle('down', faceDown);
  layer.append(el);
  const at = (x, y, rot, size, turn) =>
    `translate(${x}px, ${y}px) translate(-50%, -50%) rotate(${rot}deg) scale(${size}) scaleX(${turn})`;
  const lift = Math.min(80, Math.hypot(x1 - x0, y1 - y0) / 4);
  const middle = [(x0 + x1) / 2, (y0 + y1) / 2 - lift];
  if (faceDown) setTimeout(() => el.classList.remove('down'), ms / 2);
  el.animate(
    [
      { transform: at(x0, y0, spin - 200, scale, 1) },
      { transform: at(...middle, spin - 70, 1.2, faceDown ? 0.05 : 1), offset: 0.5 },
      { transform: at(x1, y1, spin, 1, 1) },
    ],
    { duration: ms, easing: 'cubic-bezier(.3,.1,.4,1)', fill: 'forwards' },
  );
  // a timer and not the end of the animation, which never comes if the browser stops drawing
  await wait(ms);
  el.remove();
}

/** A big word over the pile. */
export function shout(text, { sub = '', size = 1, near = null } = {}) {
  const el = document.createElement('div');
  el.className = 'shout';
  el.style.setProperty('--size', size);
  if (near) {
    const [x, y] = centre(near);
    el.style.left = `${Math.min(innerWidth - 90, Math.max(90, x))}px`;
    el.style.top = `${y}px`;
  }
  const big = document.createElement('strong');
  big.textContent = text;
  el.append(big);
  if (sub) {
    const small = document.createElement('span');
    small.textContent = sub;
    el.append(small);
  }
  layer.append(el);
  setTimeout(() => el.remove(), 1150);
}

export function floatEmoji(emoji, from) {
  const el = document.createElement('div');
  el.className = 'emoji';
  el.textContent = emoji;
  const [x, y] = centre(from);
  el.style.left = `${x}px`;
  el.style.top = `${y}px`;
  layer.append(el);
  setTimeout(() => el.remove(), 1700);
}

export function shake(power) {
  if (calm()) return;
  const d = Math.min(16, 3 + power * 1.3);
  document.getElementById('board').animate(
    [0, 1, -0.8, 0.6, -0.4, 0.2, 0].map((k, i) => ({
      transform: `translate(${k * d}px, ${(i % 2 ? -1 : 1) * k * d * 0.6}px)`,
    })),
    { duration: 380 },
  );
}

export function confetti(colours) {
  if (calm()) return;
  for (let i = 0; i < 70; i++) {
    const el = document.createElement('i');
    el.className = 'confetti';
    el.style.background = colours[i % colours.length];
    layer.append(el);
    const x = innerWidth * Math.random();
    const drift = (Math.random() - 0.5) * 160;
    el.animate(
      [
        { transform: `translate(${x}px, -20px) rotate(0)` },
        {
          transform: `translate(${x + drift}px, ${innerHeight + 30}px) rotate(${900 * Math.random() - 450}deg)`,
        },
      ],
      { duration: 1600 + Math.random() * 1600, delay: Math.random() * 500, fill: 'backwards' },
    ).onfinish = () => el.remove();
  }
}
