# Claude Watch — Claude on your Galaxy Watch (Wear OS)

A standalone Wear OS app: tap **Speak**, ask a question, and Claude answers on screen and out loud.
Works over the watch's own Wi-Fi or LTE — the phone doesn't need to be nearby.

## Features
- 🎤 Voice questions (falls back to the watch keyboard if no speech service is found)
- ⌨ Type questions with the watch keyboard
- 🔊 Replies read aloud (toggle in Settings); tap a reply to replay / stop
- 🌐 Live web search (weather, news, prices, etc.) — toggle in Settings
- Model switcher: Haiku 5.5 (fastest), Sonnet 5.5 (default), Opus 5.5 (smartest)
- Follow-up questions keep the conversation context; **New chat** clears it
- Short, plain-text answers tuned for a small round screen

## 1. Get an API key (needed — your Claude.ai subscription doesn't cover this)
1. Go to https://console.anthropic.com and sign in.
2. Add billing credit (pay-as-you-go; a few hundred watch questions typically cost very little,
   web searches add ~$10 per 1,000 searches).
3. **API Keys → Create key**. Copy it (starts with `sk-ant-`).

## 2. Build the APK

### Option A — GitHub (no software to install)
1. Create a **private** repo on github.com and upload this whole folder (keep the `.github` folder).
2. Optional but recommended: **Settings → Secrets and variables → Actions → New repository secret**,
   name `ANTHROPIC_API_KEY`, value = your key. This saves typing a long key on the watch.
3. Go to the **Actions** tab → **Build watch APK** → **Run workflow**.
4. After ~5 minutes, open the finished run and download **claude-watch-apk** (unzip it to get `app-debug.apk`).

### Option B — Android Studio
1. Open this folder in Android Studio (Ladybug or newer).
2. Optional: add `ANTHROPIC_API_KEY=sk-ant-...` to `local.properties`.
3. **Build → Build App Bundle(s)/APK(s) → Build APK(s)**.

> ⚠️ If you bake the key in, the APK contains it. Don't share the APK or make the repo public.

## 3. Install on the Galaxy Watch
**On the watch:**
1. Settings → About watch → Software information → tap **Software version** 5 times (Developer options on).
2. Settings → Developer options → turn on **ADB debugging** and **Wireless debugging**.
3. Make sure watch and PC/phone are on the same Wi-Fi.

**Easiest — from your Android phone:** install a Wear OS sideloading app from the Play Store
(e.g. "Bugjaeger" or "Wear Installer 2"), pair with the watch's IP/pairing code shown under
Wireless debugging, and install `app-debug.apk`.

**Or from a PC with adb:**
```
adb pair <watch-ip>:<pair-port>      # enter the pairing code shown on the watch
adb connect <watch-ip>:<port>
adb install app-debug.apk
```

## 4. Use it
- Open **Claude Watch** from the app list. If you didn't bake in the key, Settings opens first —
  tap **API key** and enter/paste it.
- Tip: long-press a watch button → set Claude Watch as a quick-launch app, or add it to a tile/shortcut.

## Troubleshooting
- **"API key rejected"** — re-enter the key, check it hasn't been revoked.
- **Credit / billing errors** — top up at console.anthropic.com.
- **Voice button opens the keyboard** — no speech service on the watch; use the keyboard's mic button.
- **No sound** — check watch media volume or connect Bluetooth earbuds.
