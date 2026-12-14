import { host } from './kipkit-sdk/index.js';
import { balances, csv, formatMoney, newId, parseAmount, settle, summaryText } from './logic.js';

const status = document.getElementById('status');
const exportBox = document.getElementById('export');
let state = { people: [], expenses: [], symbol: '$', ...(await host.storage.get('state')) };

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

const nameOf = (id) => state.people.find((person) => person.id === id)?.name ?? '?';
const money = (cents) => formatMoney(cents, state.symbol);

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

function renderPeople() {
  const inUse = new Set(
    state.expenses.flatMap((entry) =>
      entry.type === 'payment' ? [entry.from, entry.to] : [entry.payerId, ...entry.participants],
    ),
  );
  document.getElementById('people').replaceChildren(
    ...state.people.map((person) =>
      el(
        'span',
        { class: 'chip' },
        person.name,
        inUse.has(person.id)
          ? ''
          : el(
              'button',
              {
                type: 'button',
                'aria-label': `Remove ${person.name}`,
                onclick: async () => {
                  state.people = state.people.filter((entry) => entry.id !== person.id);
                  await save();
                },
              },
              '\u00d7',
            ),
      ),
    ),
  );
  const payer = document.getElementById('payer');
  const previous = payer.value;
  payer.replaceChildren(
    ...state.people.map((person) => el('option', { value: person.id }, person.name)),
  );
  if (state.people.some((person) => person.id === previous)) payer.value = previous;
  const checked = new Set(
    [...document.querySelectorAll('#shares input:checked')].map((input) => input.value),
  );
  const known = new Set(
    [...document.querySelectorAll('#shares input')].map((input) => input.value),
  );
  document.getElementById('shares').replaceChildren(
    ...state.people.map((person) =>
      el(
        'label',
        {},
        el('input', {
          type: 'checkbox',
          value: person.id,
          ...(!known.has(person.id) || checked.has(person.id) ? { checked: '' } : {}),
        }),
        person.name,
      ),
    ),
  );
}

function renderBalances() {
  const net = balances(state.people, state.expenses);
  const box = document.getElementById('balances');
  if (state.people.length === 0) {
    box.replaceChildren(el('p', { class: 'empty' }, 'Add the people first.'));
  } else {
    box.replaceChildren(
      ...state.people.map((person) => {
        const amount = net[person.id];
        return el(
          'div',
          { class: 'balance' },
          el('span', {}, person.name),
          el(
            'span',
            { class: `amount ${amount > 0 ? 'plus' : amount < 0 ? 'minus' : 'muted'}` },
            amount === 0
              ? 'settled'
              : amount > 0
                ? `is owed ${money(amount)}`
                : `owes ${money(-amount)}`,
          ),
        );
      }),
    );
  }
  document.getElementById('transfers').replaceChildren(
    ...settle(net).map((transfer) =>
      el(
        'div',
        { class: 'card transfer' },
        el(
          'div',
          { class: 'grow' },
          el('strong', {}, nameOf(transfer.from)),
          ' pays ',
          el('strong', {}, nameOf(transfer.to)),
          ' ',
          el('span', { class: 'amount' }, money(transfer.amount)),
        ),
        el(
          'button',
          {
            type: 'button',
            onclick: async () => {
              state.expenses.push({
                id: newId(),
                type: 'payment',
                from: transfer.from,
                to: transfer.to,
                amount: transfer.amount,
                date: new Date().toLocaleDateString('en-CA'),
              });
              await save();
            },
          },
          'Mark paid',
        ),
      ),
    ),
  );
}

function renderExpenses() {
  const box = document.getElementById('expenses');
  if (state.expenses.length === 0) {
    box.replaceChildren(el('p', { class: 'empty' }, 'No expenses yet.'));
    return;
  }
  box.replaceChildren(
    ...[...state.expenses].reverse().map((entry) =>
      el(
        'div',
        { class: 'card row' },
        el(
          'div',
          { class: 'grow' },
          el(
            'strong',
            {},
            entry.type === 'payment'
              ? `${nameOf(entry.from)} paid back ${nameOf(entry.to)}`
              : entry.what,
          ),
          el(
            'div',
            { class: 'muted' },
            entry.type === 'payment'
              ? entry.date
              : `${entry.date} - paid by ${nameOf(entry.payerId)}, ${entry.participants.length} ways`,
          ),
        ),
        el('span', { class: 'amount' }, money(entry.amount)),
        el(
          'button',
          {
            class: 'link',
            type: 'button',
            'aria-label': 'Delete',
            onclick: async () => {
              state.expenses = state.expenses.filter((other) => other.id !== entry.id);
              await save();
            },
          },
          '\u00d7',
        ),
      ),
    ),
  );
}

function render() {
  document.getElementById('currency').value = state.symbol;
  renderPeople();
  renderBalances();
  renderExpenses();
}

document.getElementById('people-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const input = document.getElementById('person');
  const name = input.value.trim();
  if (!name) return;
  if (state.people.some((person) => person.name.toLowerCase() === name.toLowerCase())) {
    say(`${name} is already in the list.`);
    return;
  }
  state.people.push({ id: newId(), name });
  input.value = '';
  say('');
  await save();
});

document.getElementById('expense-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const amount = parseAmount(document.getElementById('amount').value);
  const participants = [...document.querySelectorAll('#shares input:checked')].map(
    (input) => input.value,
  );
  const payerId = document.getElementById('payer').value;
  if (state.people.length < 2) return say('Add at least two people first.');
  if (amount === null) return say('Type an amount like 48.50.');
  if (participants.length === 0) return say('Choose who shares this expense.');
  state.symbol = document.getElementById('currency').value.trim().slice(0, 4);
  state.expenses.push({
    id: newId(),
    what: document.getElementById('what').value.trim(),
    amount,
    payerId,
    participants,
    date: new Date().toLocaleDateString('en-CA'),
  });
  document.getElementById('what').value = '';
  document.getElementById('amount').value = '';
  say('');
  await save();
});

function show(text) {
  exportBox.value = text;
  exportBox.hidden = false;
  exportBox.focus();
  exportBox.select();
}

document
  .getElementById('export-text')
  .addEventListener('click', () => show(summaryText(state.people, state.expenses, state.symbol)));
document
  .getElementById('export-csv')
  .addEventListener('click', () => show(csv(state.people, state.expenses)));
document.getElementById('copy').addEventListener('click', async () => {
  if (exportBox.hidden) return say('Choose Summary or CSV first.');
  try {
    await navigator.clipboard.writeText(exportBox.value);
    say('Copied.');
  } catch {
    exportBox.select();
    say('Select the text and copy it.');
  }
});

document.getElementById('reset').replaceWith(
  twoStep(
    el('button', { class: 'danger', type: 'button', id: 'reset' }, 'Delete everything'),
    'Delete everything',
    async () => {
      state = { people: [], expenses: [], symbol: state.symbol };
      exportBox.hidden = true;
      await save();
    },
  ),
);

render();
