import { host } from './kipkit-sdk/index.js';

const $ = (id) => document.getElementById(id);
const FORECAST = 'https://api.open-meteo.com/v1/forecast';
const GEOCODING = 'https://geocoding-api.open-meteo.com/v1/search';

let place = await host.storage.get('place');
let settings = { enabled: true, threshold: 50, ...(await host.storage.get('settings')) };

const say = (message) => {
  $('status').textContent = message;
};

function text(tag, content, className = '') {
  const node = document.createElement(tag);
  node.textContent = content;
  if (className) node.className = className;
  return node;
}

async function getJson(url) {
  const response = await fetch(url);
  if (!response.ok) throw new Error(`HTTP ${response.status}`);
  return response.json();
}

function renderPlace() {
  $('place').replaceChildren(
    place ? text('strong', place.name) : text('span', 'No place yet.', 'muted'),
  );
}

async function renderTomorrow() {
  if (!place) return;
  try {
    const url = `${FORECAST}?latitude=${encodeURIComponent(place.latitude)}&longitude=${encodeURIComponent(place.longitude)}&daily=precipitation_probability_max,precipitation_sum&forecast_days=2&timezone=auto`;
    const { daily } = await getJson(url);
    const chance = daily.precipitation_probability_max[1];
    const millimetres = daily.precipitation_sum[1];
    $('tomorrow').replaceChildren(
      text(
        'strong',
        chance === null || chance === undefined ? 'No forecast yet' : `${chance}% chance of rain`,
      ),
      text('div', `${millimetres ?? 0} mm expected on ${daily.time[1]}`, 'muted'),
    );
  } catch {
    $('tomorrow').replaceChildren(
      text('span', 'Could not load tomorrow. Check your connection.', 'muted'),
    );
  }
}

async function renderForecast() {
  if (!place) return;
  renderTomorrow();
  $('forecast-note').textContent = 'Loading...';
  try {
    const url = `${FORECAST}?latitude=${encodeURIComponent(place.latitude)}&longitude=${encodeURIComponent(place.longitude)}&hourly=precipitation_probability&forecast_hours=12&timezone=auto`;
    const { hourly } = await getJson(url);
    $('hours').replaceChildren(
      ...hourly.time.map((time, index) => {
        const chance = hourly.precipitation_probability[index] ?? 0;
        const column = document.createElement('div');
        const bar = text('div', '', `col ${chance >= settings.threshold ? 'wet' : ''}`);
        bar.style.height = `${Math.round(chance * 0.9)}px`;
        bar.title = `${chance}%`;
        column.append(bar, time.slice(11, 13), document.createElement('br'), `${chance}%`);
        return column;
      }),
    );
    const worst = Math.max(...hourly.precipitation_probability);
    $('forecast-note').textContent =
      worst >= settings.threshold
        ? `Rain is likely in the next 12 hours (up to ${worst}%).`
        : `No rain expected soon (at most ${worst}%).`;
  } catch {
    $('forecast-note').textContent = 'Could not load the forecast. Check your connection.';
  }
}

async function renderCheck() {
  const last = await host.storage.get('lastCheck');
  const lastAlert = await host.storage.get('lastAlertAt');
  const lines = [];
  if (!host.has('background')) {
    $('background-note').hidden = false;
    lines.push('Background checks: off');
  } else {
    lines.push('Background checks: on, about every 30 minutes');
  }
  lines.push(
    last
      ? `Last check: ${new Date(last.at).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })} - ${last.error ? `failed (${last.error})` : `tomorrow ${last.tomorrow ?? '?'}%`}`
      : 'Last check: not yet',
  );
  if (lastAlert)
    lines.push(
      `Last alert: ${new Date(lastAlert).toLocaleString([], { weekday: 'short', hour: '2-digit', minute: '2-digit' })}`,
    );
  $('check').replaceChildren(...lines.map((line) => text('div', line, 'muted')));
}

async function choose(result) {
  place = {
    name: [result.name, result.admin1, result.country].filter(Boolean).join(', '),
    latitude: Math.round(result.latitude * 1000) / 1000,
    longitude: Math.round(result.longitude * 1000) / 1000,
  };
  await host.storage.set('place', place);
  $('results').replaceChildren();
  say('');
  renderPlace();
  await renderForecast();
}

$('search').addEventListener('submit', async (event) => {
  event.preventDefault();
  const query = $('query').value.trim();
  if (!query) return;
  say('Searching...');
  try {
    const { results = [] } = await getJson(
      `${GEOCODING}?name=${encodeURIComponent(query)}&count=5&language=en&format=json`,
    );
    say(results.length === 0 ? 'No city found.' : '');
    $('results').replaceChildren(
      ...results.map((result) => {
        const button = text(
          'button',
          [result.name, result.admin1, result.country].filter(Boolean).join(', '),
        );
        button.type = 'button';
        button.addEventListener('click', () => choose(result));
        return button;
      }),
    );
  } catch {
    say('Search failed. Check your connection.');
  }
});

async function saveSettings() {
  settings = {
    enabled: $('enabled').checked,
    threshold: Number($('threshold').value),
  };
  await host.storage.set('settings', settings);
  say('Saved.');
  await renderForecast();
}

$('settings').addEventListener('change', saveSettings);
$('enabled').checked = settings.enabled;
$('threshold').value = String(settings.threshold);

$('test').addEventListener('click', async () => {
  try {
    await host.notify({
      title: 'Rain Alert test',
      body: 'This is how an alert looks.',
      tag: 'rain-test',
    });
    say('Sent.');
  } catch (error) {
    say(`Not sent: ${error.code ?? error.message}`);
  }
});

host.on('resume', renderCheck);
renderPlace();
await renderCheck();
await renderForecast();
