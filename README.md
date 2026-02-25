# Home Assistant Monitor – Android App

A native Android app to remotely monitor your Home Assistant instance.

## Features
- **Energy Monitoring** – lists all energy/power/voltage/current sensors from HA with live values and filter options
- **Updates** – shows all `update.*` entities, highlights available updates, lets you install or skip them
- **Settings** – store your HA URL + Long-Lived Access Token, test connection, optional self-signed SSL trust

## How to Build

### Prerequisites
- Android Studio (Hedgehog or newer)
- JDK 17+
- Android device or emulator (minSdk 26 / Android 8+)

### Steps
1. Open **Android Studio** → `File → Open` → select this folder (`HomeAssistantApp`)
2. Let Gradle sync complete
3. Run on your device/emulator with the ▶ button

### First Launch
1. You'll be taken straight to **Settings**
2. Enter your HA URL, e.g. `https://homeassistant.local:8123` or your DuckDNS address
3. Generate a token in HA: **Profile → Security → Long-Lived Access Tokens → Create Token**
4. Paste the token, tap **Test Connection**, then **Save**

## Architecture
```
MainActivity           ← toolbar + bottom navigation
├── EnergyFragment     ← fetches /api/states, filters energy entities, shows RecyclerView
├── UpdatesFragment    ← fetches /api/states (update.*), shows install/skip actions
└── SettingsActivity   ← stores prefs: url, token, self-signed SSL

api/
└── HomeAssistantApi   ← coroutine-based HTTP client using HttpURLConnection (no 3rd-party HTTP lib)
```

## Notes
- No third-party HTTP libraries used – only standard Android `HttpURLConnection`
- The app uses the [Home Assistant REST API](https://developers.home-assistant.io/docs/api/rest/)
- `cleartext` traffic is allowed so you can use `http://` for local network access
- Self-signed SSL: tick the checkbox in Settings to bypass certificate validation
