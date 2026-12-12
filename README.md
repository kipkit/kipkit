# Kipkit

Install web mini apps from a link, as if they were native apps, and give them capabilities the web lacks: scheduled notifications, background tasks, encrypted secrets and files. No mandatory server, no Electron, no per-app installer.

```
Your AI builds the app (React, Angular, Vue, plain HTML…)
        │  kipkit publish
        ▼
Registry (production, your server or your PC)  ──►  link / code / QR
        │
        ▼
Launcher (Android / Windows): permission sheet → download → verify → icon in the app grid
```

## Status

Phase 0 (specification). See [`docs/STATUS.md`](docs/STATUS.md).

## Documentation

Start with [`docs/README.md`](docs/README.md).

## For AI agents

Read [`CLAUDE.md`](CLAUDE.md) (or [`AGENTS.md`](AGENTS.md)).

## License

To be decided (see open decisions in `docs/STATUS.md`).
