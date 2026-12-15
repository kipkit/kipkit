---
title: Files and clipboard
section: Build
order: 5
description: host.files.open, host.files.save and host.clipboard.write: parameters, results and errors.
---

# Files and clipboard

> **Not in the launcher yet.** These APIs are specified, and the polyfill implements them in a browser, but in the launcher `host.has('files.open')`, `host.has('files.save')` and `host.has('clipboard.write')` are `false` today. Write the app with a fallback (a plain `<input type=file>`, a download link) so it works either way. The [SDK reference](../reference/sdk.md) says when this changes.

## `host.files.open` (permission `files.read`)

Always mediated by the system picker: the app never sees paths and cannot read a file the user did not choose.

```js
const files = await host.files.open({ accept: ['image/*', '.pdf'], multiple: true });
for (const file of files) {
  const blob = await (await fetch(file.url)).blob();   // single-use URL on your origin
  console.log(file.name, file.type, file.size);
}
```

Returns `Promise<Array<{ name, type, size, url }>>`. The `url` is single use and expires after a few minutes. Rejects with `E_CANCELLED` if the user closes the picker, `E_PERMISSION_DENIED`, or `E_INVALID_ARGUMENT`.

## `host.files.save` (permission `files.write`)

```js
const { saved } = await host.files.save({
  name: 'report.csv',
  type: 'text/csv',
  data: csvText,                 // Blob, ArrayBuffer or string
});
```

Shows the system save dialog. Returns `{ saved: boolean }` (`false` if the user cancelled the dialog). Errors: `E_PERMISSION_DENIED`, `E_INVALID_ARGUMENT`, `E_QUOTA_EXCEEDED`.

## `host.clipboard.write` (permission `clipboard.write`)

```js
await host.clipboard.write('K7Q-2XM');
```

Copies text to the clipboard. There is **no clipboard read**. Errors: `E_PERMISSION_DENIED`, `E_INVALID_ARGUMENT` (text too long).

Size limits are listed under [Files](../reference/sdk.md#files) and [Clipboard](../reference/sdk.md#clipboard) in the reference.
