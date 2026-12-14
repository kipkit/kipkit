import { host } from './kipkit-sdk/index.js';
import {
  bestStreak,
  completionRate,
  currentStreak,
  dateKey,
  lastDays,
  newHabit,
  reminderFor,
  toggleDone,
} from './logic.js';

const list = document.getElementById('list');
const status = document.getElementById('status');
const canRemind = host.has('schedule');
let state = { habits: [], ...(await host.storage.get('state')) };
let today = dateKey(new Date());

function el(tag, attributes = {}, ...children) {
  const node = document.createElement(tag);
  for (const [name, value] of Object.entries(attributes)) {
    if (name === 'class') node.className = value;
    else if (name.startsWith('on')) node.addEventListener(name.slice(2), value);
    else node.setAttribute(name, value);
  }
  node.append(...children);
  return node;
}

function say(message) {
  status.textContent = message;
}

async function save() {
  await host.storage.set('state', state);
  render();
}

async function applyReminder(habit) {
  if (!canRemind) return;
  try {
    if (habit.reminder) await host.schedule(reminderFor(habit, today));
    else await host.cancel(`habit-${habit.id}`);
  } catch (error) {
    say(`Reminder not set: ${error.code ?? error.message}`);
  }
}

async function toggle(habit) {
  habit.done = toggleDone(habit.done, today);
  await save();
}

/** Android WebViews of Kipkit have no confirm() dialog, so a destructive button asks for a second tap. */
function twoStep(button, label, action) {
  let armed = false;
  button.addEventListener('click', () => {
    if (!armed) {
      armed = true;
      button.textContent = 'Tap again to confirm';
      setTimeout(() => {
        armed = false;
        button.textContent = label;
      }, 4000);
      return;
    }
    action();
  });
  return button;
}

async function remove(habit) {
  state.habits = state.habits.filter((entry) => entry.id !== habit.id);
  if (canRemind) await host.cancel(`habit-${habit.id}`).catch(() => {});
  await save();
}

async function setReminder(habit, time) {
  habit.reminder = time || null;
  await applyReminder(habit);
  say(time ? `Reminder every day at ${time}.` : 'Reminder removed.');
  await save();
}

function card(habit) {
  const streak = currentStreak(habit.done, today);
  const doneToday = habit.done.includes(today);
  const dots = lastDays(today, 14).map((key) =>
    el('span', {
      class: `${habit.done.includes(key) ? 'on' : ''} ${key === today ? 'today' : ''}`,
      title: key,
    }),
  );
  const rate = Math.round(completionRate(habit.done, today, habit.createdAt) * 100);
  const timeInput = el('input', {
    type: 'time',
    value: habit.reminder ?? '',
    'aria-label': 'Reminder time',
  });
  const more = el(
    'div',
    { class: 'more' },
    el(
      'div',
      { class: 'stats muted' },
      el('span', {}, `Best streak: ${bestStreak(habit.done)}`),
      el('span', {}, `Last 30 days: ${rate}%`),
      el('span', {}, `Total: ${habit.done.length}`),
    ),
    canRemind
      ? el(
          'div',
          { class: 'row', style: 'margin-top:10px' },
          el('span', { class: 'muted' }, 'Remind me at'),
          timeInput,
          el(
            'button',
            { type: 'button', onclick: () => setReminder(habit, timeInput.value) },
            'Set',
          ),
          habit.reminder
            ? el(
                'button',
                { class: 'link', type: 'button', onclick: () => setReminder(habit, '') },
                'Remove',
              )
            : '',
        )
      : el('p', { class: 'muted' }, 'Reminders need the Kipkit app.'),
    el(
      'div',
      { style: 'margin-top:10px' },
      twoStep(
        el('button', { class: 'danger', type: 'button' }, 'Delete habit'),
        'Delete habit',
        () => remove(habit),
      ),
    ),
  );
  more.hidden = true;
  return el(
    'article',
    { class: 'card habit' },
    el(
      'div',
      { class: 'row' },
      el(
        'button',
        {
          class: 'check',
          type: 'button',
          'aria-pressed': String(doneToday),
          'aria-label': `Mark ${habit.name} done today`,
          onclick: () => toggle(habit),
        },
        doneToday ? '\u2713' : '',
      ),
      el(
        'div',
        { class: 'grow' },
        el('h3', {}, habit.name),
        el(
          'div',
          { class: 'muted' },
          habit.reminder ? `Reminder ${habit.reminder}` : 'No reminder',
        ),
      ),
      el('div', { class: 'streak' }, `${streak} day${streak === 1 ? '' : 's'}`),
    ),
    el('div', { class: 'dots', 'aria-hidden': 'true' }, ...dots),
    el(
      'button',
      {
        class: 'link',
        type: 'button',
        onclick: () => {
          more.hidden = !more.hidden;
        },
      },
      'Stats and settings',
    ),
    more,
  );
}

function render() {
  document.getElementById('today').textContent = new Date().toLocaleDateString(undefined, {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
  });
  list.replaceChildren(
    ...(state.habits.length === 0
      ? [el('p', { class: 'empty' }, 'No habits yet. Add one below and tick it off each day.')]
      : state.habits.map(card)),
  );
}

document.getElementById('add').addEventListener('submit', async (event) => {
  event.preventDefault();
  const input = document.getElementById('name');
  if (!input.value.trim()) return;
  state.habits.push(newHabit(input.value, today));
  input.value = '';
  await save();
});

// A new calendar day can start while the app is in the background.
host.on('resume', () => {
  today = dateKey(new Date());
  render();
});

render();
