# Privacy Policy — Noise

**Package:** `com.ninesisters.noise`  
**Developer:** Nine Sisters  
**Effective:** December 2026

## Data Collection

**Noise does not collect, store, transmit, or share any personal data.**

The app works 100% offline. All audio synthesis (brown noise, green noise, and binaural tones) is generated locally on your device in real time. There are no user accounts, no analytics SDKs, no crash telemetry, and no advertisements.

## Local Storage

Your preferences (sound mix, carrier frequencies, volume, fade durations, and scheduled alarm time) are stored strictly locally on your device using Android SharedPreferences and never leave your device.

## Permissions Used

- **Foreground Service (Media Playback):** Keeps sound playback running reliably while the screen is off and provides lock-screen media controls.
- **Notifications:** Displays playback controls in the notification shade and media player.
- **Alarms & Reminders (`SCHEDULE_EXACT_ALARM`):** Triggers your optional scheduled delayed-start playback and sleep countdown timer accurately.
- **Wake Lock & Boot Completed:** Prevents audio dropouts while the screen is locked and restores your scheduled alarm if your phone restarts.

## Contact

For questions about this privacy policy, contact the developer via the Google Play store listing contact email.
