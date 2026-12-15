// Vendored bundle: documentation URLs and error text are not requests.
const DOCS = 'https://docs.tracker-example.io/errors';
export function fail(code) {
  throw new Error('Failed (' + code + '). See ' + DOCS + ' or "https://help.tracker-example.io/x"');
}
