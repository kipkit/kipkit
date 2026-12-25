# 0018. A small rooms server for the Last Card sample app

**Status:** Accepted · **Date:** 2026-12-25

## Context

The owner wants Last Card (`examples/cards`) to be played by several people, each on their own phone; passing one phone around was tried and rejected. Phones cannot talk to each other from an app: the launcher removes WebRTC (`SEC-RT-26..29`) and there is no local discovery. So the app needs a server to meet on. It is also the first sample that shows an app with a backend of its own.

## Decision

- **`packages/cards-server`**: a Cloudflare Worker on `cards.kipkit.dev` with one SQLite Durable Object per room, WebSockets with hibernation, and one alarm for bots, turn time and expiry. It fits Workers Free.
- **The server runs the game.** It uses the app's own rules (`examples/cards/table.js`), so there is one set of rules for bots on the phone and for rooms. Each phone gets its own cards and only the number of cards of the others.
- **No accounts.** A five character code opens the door to a room; a random token per seat gives the seat back after losing the connection. A room holds the names people typed and the game, and is deleted 10 minutes after the last person goes or after an hour without a move. Nothing is logged.
- **The same Worker serves the app** as a web page, so an invite link works for friends without Kipkit.

## Alternatives considered

| Alternative | Why not |
| --- | --- |
| Passing one phone around | Rejected by the owner |
| A server that only relays messages between phones | One phone would hold everybody's cards: easy to cheat, and the game dies with it |
| Polling a stateless Worker with KV | Slow to react, and KV is not consistent enough for turns |
| A generic multiplayer service or SDK capability | Nobody else needs it yet; revisit with Kipkit Cloud ([ADR 0014](0014-open-core-license-and-business-model.md)) |

## Consequences

- `SEC-CARDS-01..05` in [`../02-security.md`](../02-security.md).
- The app declares `cards.kipkit.dev` in `network.connect`. Games against bots still work offline.
- A change to the rules has to be deployed (`pnpm --filter @kipkit/cards-server run deploy`) as well as published.
- The website's privacy policy has to mention it.
