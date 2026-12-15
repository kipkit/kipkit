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

Tap **Add app**. There are three ways in, and they all lead to the same app page:

| You have | Do this |
| --- | --- |
| A code such as `089-MMK` | Type it into **Code or link**. A bare code is looked up only in your default registry (`apps.kipkit.dev` unless you changed it). |
| A link such as `https://apps.kipkit.dev/i/089MMK` | Tap it anywhere on your phone (it opens Kipkit), or paste it into **Code or link**. |
| A QR code | Tap **Scan QR** and point the camera at it. |

You can also use a code for another registry: `K7Q2XM@apps.example.com`. See [Codes, links and QR](concepts/codes-links-qr.md) for every accepted form.

## Find apps

Tap **Find apps** on the home screen to browse the apps of your registry. You can search by name or description, filter by *All*, *Not installed* or *Installed*, and sort A to Z or Z to A. Tap an app to open its page.

## The app page

Before anything is installed you see the app's own full-screen page: its icon, name, author, version and size, what it does, **what it can do** (its [permissions](concepts/permissions.md) in plain words), a **Connects to** list of the sites it may reach ("Kipkit blocks any other address"), and where it comes from, including the **author key fingerprint**. Tap **Install** to accept all of it, or **Not now**. Nothing is installed until you do.

An installed app has the same page, with **Open** and **Share** buttons, plus *Add to home screen*, *Clear saved data* and *Uninstall*. **Share** opens the Android share sheet with the app's install link, such as `https://apps.kipkit.dev/i/089MMK`.

Install links on `apps.kipkit.dev` and `beta.kipkit.dev` open Kipkit directly when it is installed (Android App Links), so tapping a link in a chat or an email goes straight to the app page.

## Try a sample app

The [sample apps](reference/examples.md) are published in the default registry: Habit Streaks `089-MMK`, Pill Reminders `0AM-ZB6`, Shared Expenses `3AH-TTV`, Focus Timer `9ED-6ZA` and Rain Alert `YXE-WFW`.

## If something fails

The launcher shows a plain-language message and, expandable, a technical code such as `E_INTEGRITY` or `E_KEY_MISMATCH`. The codes are listed in the [registry reference](reference/registry.md#client-error-codes) and the [manifest reference](reference/manifest.md#zip-container-rules). A failed install leaves nothing behind.
