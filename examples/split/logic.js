// Pure money maths. Amounts are integer cents, so nothing drifts by a fraction of a cent.

/** "12.5", "12,50", "1 200.00" -> cents, or null when it is not a positive amount with at most 2 decimals. */
export function parseAmount(text) {
  const clean = text.trim().replace(/\s/g, '').replace(',', '.');
  if (!/^\d+(\.\d{1,2})?$/.test(clean)) return null;
  const [whole, fraction = ''] = clean.split('.');
  const cents = Number(whole) * 100 + Number(fraction.padEnd(2, '0'));
  return Number.isSafeInteger(cents) && cents > 0 ? cents : null;
}

export function formatMoney(cents, symbol = '') {
  const sign = cents < 0 ? '-' : '';
  const abs = Math.abs(cents);
  return `${sign}${symbol}${Math.floor(abs / 100)}.${String(abs % 100).padStart(2, '0')}`;
}

/** Splits [cents] between [ids] as evenly as possible; the leftover cents go one each to the first people, in the given order. */
export function splitEqual(cents, ids) {
  const base = Math.floor(cents / ids.length);
  const extra = cents - base * ids.length;
  return Object.fromEntries(ids.map((id, index) => [id, base + (index < extra ? 1 : 0)]));
}

/**
 * Net balance per person in cents: positive = is owed money, negative = owes money.
 * An expense is { payerId, amount, participants }; a payment ({ type: 'payment', from, to, amount }) moves money from one person to another.
 */
export function balances(people, expenses) {
  const net = Object.fromEntries(people.map((person) => [person.id, 0]));
  for (const entry of expenses) {
    if (entry.type === 'payment') {
      net[entry.from] += entry.amount;
      net[entry.to] -= entry.amount;
      continue;
    }
    net[entry.payerId] += entry.amount;
    for (const [id, share] of Object.entries(splitEqual(entry.amount, entry.participants)))
      net[id] -= share;
  }
  return net;
}

/** The fewest-ish transfers that clear every balance: the biggest debtor pays the biggest creditor, repeatedly. */
export function settle(net) {
  const debtors = [];
  const creditors = [];
  for (const [id, amount] of Object.entries(net)) {
    if (amount < 0) debtors.push({ id, amount: -amount });
    if (amount > 0) creditors.push({ id, amount });
  }
  const bySize = (a, b) => b.amount - a.amount || a.id.localeCompare(b.id);
  const transfers = [];
  while (debtors.length > 0 && creditors.length > 0) {
    debtors.sort(bySize);
    creditors.sort(bySize);
    const debtor = debtors[0];
    const creditor = creditors[0];
    const amount = Math.min(debtor.amount, creditor.amount);
    transfers.push({ from: debtor.id, to: creditor.id, amount });
    debtor.amount -= amount;
    creditor.amount -= amount;
    if (debtor.amount === 0) debtors.shift();
    if (creditor.amount === 0) creditors.shift();
  }
  return transfers;
}

export function newId() {
  return `${Date.now().toString(36)}${Math.random().toString(36).slice(2, 6)}`;
}

function nameOf(people, id) {
  return people.find((person) => person.id === id)?.name ?? '?';
}

/** Plain-text summary to paste into a chat. */
export function summaryText(people, expenses, symbol) {
  const lines = ['Shared expenses', ''];
  for (const entry of expenses) {
    lines.push(
      entry.type === 'payment'
        ? `${nameOf(people, entry.from)} paid back ${nameOf(people, entry.to)}: ${formatMoney(entry.amount, symbol)}`
        : `${entry.what}: ${formatMoney(entry.amount, symbol)} paid by ${nameOf(people, entry.payerId)} (split ${entry.participants.length} ways)`,
    );
  }
  const transfers = settle(balances(people, expenses));
  lines.push('', transfers.length === 0 ? 'All settled.' : 'To settle up:');
  for (const transfer of transfers)
    lines.push(
      `${nameOf(people, transfer.from)} pays ${nameOf(people, transfer.to)} ${formatMoney(transfer.amount, symbol)}`,
    );
  return lines.join('\n');
}

function csvCell(value) {
  const text = String(value);
  return /[",\n]/.test(text) ? `"${text.replaceAll('"', '""')}"` : text;
}

/** One row per person per expense, so a spreadsheet can total anything. */
export function csv(people, expenses) {
  const rows = [['date', 'what', 'amount', 'paid_by', 'person', 'share']];
  for (const entry of expenses) {
    if (entry.type === 'payment') {
      rows.push([
        entry.date,
        'payment',
        formatMoney(entry.amount),
        nameOf(people, entry.from),
        nameOf(people, entry.to),
        formatMoney(-entry.amount),
      ]);
      continue;
    }
    for (const [id, share] of Object.entries(splitEqual(entry.amount, entry.participants))) {
      rows.push([
        entry.date,
        entry.what,
        formatMoney(entry.amount),
        nameOf(people, entry.payerId),
        nameOf(people, id),
        formatMoney(share),
      ]);
    }
  }
  return rows.map((row) => row.map(csvCell).join(',')).join('\n');
}
