import { host } from './kipkit-sdk/index.js';

const opens = ((await host.storage.get('opens')) ?? 0) + 1;
await host.storage.set('opens', opens);
document.getElementById('count').textContent = String(opens);

const status = document.getElementById('status');
document.getElementById('notify').addEventListener('click', async () => {
  try {
    await host.notify({ title: host.app.name, body: 'Hello from kipkit' });
    status.textContent = 'Notification sent.';
  } catch (error) {
    status.textContent = `Not sent: ${error.code ?? error.message}`;
  }
});
