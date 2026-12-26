# @kipkit/cards-server

Rooms for the Last Card sample app ([`examples/cards`](../../examples/cards)): a Cloudflare Worker with one Durable Object per room, on `cards.kipkit.dev`. It runs the app's own rules (`table.js`) and also serves the app as a web page. Why: [ADR 0018](../../docs/adr/0018-rooms-server-for-a-sample-app.md).

- Run: `pnpm --filter @kipkit/cards-server run dev`, then open http://127.0.0.1:8787 in two windows.
- Deploy: `pnpm --filter @kipkit/cards-server run deploy` (needs `wrangler login`).
- Tests (`SEC-CARDS-*`): `pnpm test` from the root.

A phone connects to `/ws/new` or `/ws/{CODE}` and sends `{ t: "hello", name, token }`. It gets `welcome` (its code and token) and then a `state` after every change; it sends `{ t: "act", type, … }` (the actions of `act` in `table.js`) or `{ t: "leave" }`. The text `ping` is answered with `pong`: phones use it to notice a connection that died silently.
