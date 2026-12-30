# Google Play Console Copy & Checklist (`com.ninesisters.noise`)

## Store Listing
- **App name:** `Noise`
- **Short description (74/80 chars):**
  `Minimalist offline brown, green & binaural noise generator with sleep timer.`
- **Full description:**
  ```text
  Noise is a calm, zero-clutter ambient sound generator built for sleep and focus. Everything is synthesized live on your device—no looped MP3 seams, no accounts, no ads, and no tracking.

  Features:
  • Real-time Brown & Green Noise — smoothly blend any percentage from deep warm brown noise to balanced nature-like green noise.
  • Combinable Binaural Layers — independently mix 3.4 Hz (Delta) and 5.4 Hz (Theta) enveloped hums, each with its own tunable carrier frequency (50–300 Hz) and instant preview.
  • Sleep Countdown — gentle fade-out timer that stops playback reliably even when your screen is off.
  • Scheduled Delayed Start (Alarm) — automatically fades in your saved mix at a scheduled time.
  • Lock-Screen Media Player & Quick Settings Tile — control playback directly from the pull-down shade.
  • 100% Offline & Private — zero data collected.
  ```

## Store Assets (in `assets/store/`)
- **App icon (512×512 PNG):** `assets/store/play_store_icon_512.png`
- **Feature graphic (1024×500 PNG):** `assets/store/feature_graphic_1024x500.png`
- **Phone screenshots:** `assets/store/screenshot_*.png`

## Privacy Policy
- Ready-to-host static HTML page: `docs/privacy.html`
- Host it on GitHub Pages (repo Settings → Pages → Source: `main` / `/docs`) and paste the resulting `https://<user>.github.io/<repo>/privacy.html` URL into Play Console.

## App Content Declarations
- **Data Safety:** Does your app collect or share any of the required user data types? → **No**.
- **Ads:** **No**, my app does not contain ads.
- **Content Rating (IARC):** Utility / Health & Fitness — no violence, no user-generated content, no sharing → **Everyone / PEGI 3**.
- **Foreground Service (`mediaPlayback`) declaration:**
  > Noise is a continuous real-time ambient audio synthesizer (brown noise, green noise, and binaural sleep tones). The `mediaPlayback` foreground service is required to sustain real-time audio synthesis with the screen off and expose Android MediaSession lock-screen / notification playback controls.
- **Exact Alarm (`SCHEDULE_EXACT_ALARM`) note:**
  > User-opt-in via Android's Alarms & reminders setting to trigger scheduled delayed-start playback and sleep countdown stop reliably while the device is in Doze mode.

## Signing Reminder
- **Signed App Bundle:** `build/app/outputs/bundle/release/app-release.aab`
- **Keystore backup:** Keep `android/upload-keystore.jks` and `android/key.properties` backed up safely outside git.
