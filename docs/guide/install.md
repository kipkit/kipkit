---
title: Install the launcher and apps
section: Start
order: 2
description: Install the Kipkit launcher on Android and add an app with a code, a link or a QR.
---

# Install the launcher and apps

## Install the launcher

1. On your Android phone, download **[kipkit.apk](https://github.com/kipkit/kipkit/releases/latest/download/kipkit.apk)**. That link always points at the newest stable release.
2. Open the file. Android asks you to allow installing apps from your browser or file manager the first time; allow it for that app only.
3. Open **Kipkit**. The first time, a short introduction explains the basics and offers the sample apps.

The launcher is a normal Android app with a normal icon. It does not replace your home screen. Android 8.0 (API 26) or newer is required.

Kipkit updates itself from GitHub releases. You choose the **stable** or **beta** channel in Settings; see [Updates and channels](concepts/updates.md).

## Add an app

Tap **Add app**. There are three ways in, and they all lead to the same review sheet:

| You have | Do this |
| --- | --- |
| A code such as `089-MMK` | Type it into **Code or link**. A bare code is looked up only in your default registry (`apps.kipkit.dev` unless you changed it). |
| A link such as `https://apps.kipkit.dev/i/089MMK` | Open it, or paste it into **Code or link**. |
| A QR code | Tap **Scan QR** and point the camera at it. |

You can also use a code for another registry: `K7Q2XM@apps.example.com`. See [Codes, links and QR](concepts/codes-links-qr.md) for every accepted form.

## The review sheet

Before anything is installed you see the app's icon, name, author, the **author key fingerprint**, the registry it comes from, its size, and **what it can do**: its [permissions](concepts/permissions.md) in plain language and the list of sites it may connect to. Accept the whole set or cancel. Nothing is installed until you confirm.

After installing, the app appears in the grid inside the launcher. Each app has its own settings page in the launcher: revoke permissions, clear its data, see where it came from, or uninstall.

## Try a sample app

The [sample apps](reference/examples.md) are published in the default registry: Habit Streaks `089-MMK`, Pill Reminders `0AM-ZB6`, Shared Expenses `3AH-TTV`, Focus Timer `9ED-6ZA` and Rain Alert `YXE-WFW`.

## If something fails

The launcher shows a plain-language message and, expandable, a technical code such as `E_INTEGRITY` or `E_KEY_MISMATCH`. The codes are listed in the [registry reference](reference/registry.md#client-error-codes) and the [manifest reference](reference/manifest.md#zip-container-rules). A failed install leaves nothing behind.
