import { host } from './kipkit-sdk/index.js';
import {
  cleanTimes,
  dateKey,
  dosesFor,
  markTaken,
  markUntaken,
  newMedication,
  recentDays,
  reminderFor,
  reminderIds,
  statusOf,
} from './logic.js';

const status = document.getElementById('status');
const canRemind = host.has('schedule');
let state = { medications: [], log: {}, ...(await host.storage.get('state')) };
let pendingTimes = ['08:00'];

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

async function syncReminders(medication) {
  if (!canRemind) return;
  const today = dateKey(new Date());
  try {
    for (const time of medication.times) await host.schedule(reminderFor(medication, time, today));
  } catch (error) {
    say(`Reminders not set: ${error.code ?? error.message}`);
  }
}

async function take(dose, day) {
  state.log = markTaken(state.log, day, dose.key, new Date());
  await save();
}

async function untake(dose, day) {
  state.log = markUntaken(state.log, day, dose.key);
  await save();
}

async function removeMedication(medication) {
  state.medications = state.medications.filter((entry) => entry.id !== medication.id);
  if (canRemind) for (const id of reminderIds(medication)) await host.cancel(id).catch(() => {});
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

function doseCard(dose, day, now) {
  const state_ = statusOf(dose, state.log, day, now);
  const takenAt = state.log[day]?.[dose.key];
  const note =
    state_ === 'taken'
      ? el(
          'span',
          { class: 'badge-taken' },
          `Taken at ${new Date(takenAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}`,
        )
      : state_ === 'missed'
        ? el('span', { class: 'badge-missed' }, 'Missed')
        : el('span', { class: 'muted' }, state_ === 'due' ? 'Time to take it' : 'Later');
  const action =
    state_ === 'taken'
      ? el('button', { type: 'button', onclick: () => untake(dose, day) }, 'Undo')
      : el(
          'button',
          {
            class: `take ${state_ === 'due' || state_ === 'missed' ? 'primary' : ''}`,
            type: 'button',
            onclick: () => take(dose, day),
          },
          'Taken',
        );
  return el(
    'div',
    { class: `card dose ${state_}` },
    el('div', { class: 'time' }, dose.time),
    el(
      'div',
      { class: 'grow' },
      el('strong', {}, dose.medication.name),
      el('div', { class: 'muted' }, dose.medication.dose || 'No dose set'),
      note,
    ),
    action,
  );
}

function renderMedication(medication) {
  return el(
    'div',
    { class: 'card' },
    el(
      'div',
      { class: 'row' },
      el(
        'div',
        { class: 'grow' },
        el('strong', {}, medication.name),
        el(
          'div',
          { class: 'muted' },
          `${medication.dose || 'No dose set'} - ${medication.times.join(', ') || 'no times'}`,
        ),
      ),
    ),
    el(
      'div',
      { style: 'margin-top:8px' },
      twoStep(el('button', { class: 'danger', type: 'button' }, 'Remove'), 'Remove', () =>
        removeMedication(medication),
      ),
    ),
  );
}

function renderPendingTimes() {
  document.getElementById('new-times').replaceChildren(
    ...pendingTimes.map((time) =>
      el(
        'span',
        { class: 'chip' },
        time,
        el(
          'button',
          {
            type: 'button',
            'aria-label': `Remove ${time}`,
            onclick: () => {
              pendingTimes = pendingTimes.filter((entry) => entry !== time);
              renderPendingTimes();
            },
          },
          '\u00d7',
        ),
      ),
    ),
  );
}

function render() {
  const now = new Date();
  const today = dateKey(now);
  document.getElementById('today').textContent = now.toLocaleDateString(undefined, {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
  });
  const doses = dosesFor(state.medications, today);
  document
    .getElementById('doses')
    .replaceChildren(
      ...(doses.length === 0
        ? [el('p', { class: 'empty' }, 'Nothing scheduled today. Add a medication below.')]
        : doses.map((dose) => doseCard(dose, today, now))),
    );
  document.getElementById('week').replaceChildren(
    ...recentDays(state.medications, state.log, now).map((entry) =>
      el(
        'div',
        {
          class: entry.due === 0 ? '' : entry.taken === entry.due ? 'all' : 'some',
          title: `${entry.day}: ${entry.taken} of ${entry.due}`,
        },
        new Date(`${entry.day}T12:00:00`).toLocaleDateString(undefined, { weekday: 'short' }),
        el(
          'div',
          { style: 'border:0;background:none;padding:2px 0 0' },
          entry.due === 0 ? '-' : `${entry.taken}/${entry.due}`,
        ),
      ),
    ),
  );
  document.getElementById('meds').replaceChildren(...state.medications.map(renderMedication));
}

document.getElementById('add-time').addEventListener('click', () => {
  const value = document.getElementById('time').value;
  pendingTimes = cleanTimes([...pendingTimes, value]);
  renderPendingTimes();
});

document.getElementById('add').addEventListener('submit', async (event) => {
  event.preventDefault();
  const name = document.getElementById('name');
  const dose = document.getElementById('dose');
  const times = cleanTimes([
    ...pendingTimes,
    ...(pendingTimes.length === 0 ? [document.getElementById('time').value] : []),
  ]);
  if (!name.value.trim() || times.length === 0) {
    say('Give it a name and at least one time.');
    return;
  }
  const medication = newMedication(name.value, dose.value, times, dateKey(new Date()));
  state.medications.push(medication);
  name.value = '';
  dose.value = '';
  pendingTimes = ['08:00'];
  renderPendingTimes();
  await syncReminders(medication);
  say(
    canRemind
      ? 'Saved. You will get a reminder at each time, even when the app is closed.'
      : 'Saved. Reminders need the Kipkit app.',
  );
  await save();
});

host.on('resume', render);
setInterval(render, 60_000);
renderPendingTimes();
render();
