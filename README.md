# OpenSAB

**A free, open-source Android app for the dashboard of Honda motorcycles with Bluetooth.** Music,
calls, messages, Google Maps turns and the weather on your bike's screen, controlled from the
handlebar switches. No account, no cloud, no ads.

[![Latest release](https://img.shields.io/github/v/release/subenoeva/OpenSAB)](../../releases/latest)
[![License: GPL v3](https://img.shields.io/badge/license-GPL--3.0--or--later-blue)](LICENSE)

[<img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="54">](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/subenoeva/OpenSAB)

---

## What you get on the dashboard

| | |
|---|---|
| **Music** | What is playing, pause and skip, volume from the handlebar. Works with any player that shows media controls on Android (Spotify, YouTube Music, Tidal...). It can start your music when the bike connects |
| **Calls** | Who is calling, answer or decline from the handlebar. Call a starred contact, or say a name |
| **Messages** | WhatsApp, Telegram, Signal and SMS shown on the dash and read aloud through your helmet headset. Reply by voice or with a ready-made answer |
| **Navigation** | The next Google Maps turn with its arrow and distance. Start a route by saying where you want to go |
| **Weather** | Current conditions and the next few hours |
| **Phone screen** | A live copy of what the dash is showing, on the phone |

The bike's screen cannot show a map: navigation is the next turn, not the route drawn on a map.
The limits of each feature are in the [wiki](../../wiki).

## Will it work with my bike?

It is ridden every day on a **2024 Honda CB650R** with the 5" colour TFT and a Google Pixel 7. Other
Hondas with the same Bluetooth unit (the ones that work with Honda's app) should work, but nobody has
confirmed it yet. When you pair a new bike the app asks whether its screen is colour TFT or
segment LCD and adapts to it.

You need:

- An **Android** phone, version 8.0 or newer, with Bluetooth. There is no iPhone version.
- **Google Maps** for navigation. Waze and other apps are not supported.

Tried it on your bike? A [compatibility report](../../issues/new/choose) helps a lot, even if it
just works. The [list of reported bikes](../../wiki/Compatible-Bikes) is in the wiki.

## Installing

### With Obtainium (recommended)

[Obtainium](https://github.com/ImranR98/Obtainium) installs apps straight from their GitHub page and
tells you when there is a new version, so you never have to check by hand.

1. Install Obtainium on your phone, from [its page](https://github.com/ImranR98/Obtainium).
2. On the phone, open this page and tap the **Get it on Obtainium** badge above. If the badge does
   not open Obtainium, open Obtainium, tap **Add App** and paste
   `https://github.com/subenoeva/OpenSAB`.
3. Tap **Install**. Updates show up in Obtainium from then on.

### Or download the APK

Each [release](../../releases) has a signed APK with its SHA-256 checksum. Download it on the
phone and open it. Android asks you to allow installing apps from your browser or file manager.

### Coming from Honda's app?

Uninstall it and forget the bike in Android's Bluetooth settings before pairing with OpenSAB, or
the bike will not pair.

### Then

Open the app, grant the permissions you want and pair the bike. Step by step, with screenshots:
[Installing](../../wiki/Installing) and [Pairing Your Bike](../../wiki/Pairing-Your-Bike).

## Your data

- No account, no server, no analytics, no ads. Google Play Services are not needed.
- The only thing the app fetches from the internet is the weather forecast, from Open-Meteo, for
  your approximate location.
- Only Bluetooth is required. Every other permission (notifications, contacts, SMS, phone,
  microphone, location) unlocks one feature, and the app works without the rest. The
  [Permissions](../../wiki/Permissions) page says what each one is for.

## Help

- **Something not working?** Check [Troubleshooting](../../wiki/Troubleshooting) and the
  [FAQ](../../wiki/FAQ), or [open an issue](../../issues/new/choose).
- **How do I use it from the handlebar?** See [Using The Cluster](../../wiki/Using-The-Cluster).
- **Questions and ideas:** [Discussions](../../discussions).
- **Another Honda?** A report helps even when everything works. If something fails, a log from one
  connection helps even more: [Contributing Traces](../../wiki/Contributing-Traces) explains how to
  get one and remove personal data from it.

Developers will find the architecture, the build instructions and the Bluetooth protocol, frame by
frame, in the [wiki](../../wiki).

## Legal

OpenSAB is an independent project and is not affiliated with, endorsed by or supported by Honda
Motor Co., Ltd. "Honda" and model names are trademarks of their owners and are used here only to
describe compatibility. The protocol was documented for the sole purpose of interoperability and the
app contains no third-party code. Use it at your own risk and never interact with the phone while
riding.

## License

Copyright (C) 2026 The OpenSAB contributors

OpenSAB is free software: you can redistribute it and/or modify it under the terms of the
[GNU General Public License](LICENSE) as published by the Free Software Foundation, either version 3
of the License, or (at your option) any later version. It is distributed in the hope that it will be
useful, but WITHOUT ANY WARRANTY; see the license for details.
