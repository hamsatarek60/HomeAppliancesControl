# Home Appliances Control (CSE322)

Android Studio project for the CSE322 Home Appliances Control prototype. It uses Bluetooth Classic SPP to communicate with an HC-05 at **9600 baud**.

## Implemented app features

- Select an already-paired Bluetooth device and connect to the HC-05.
- Lamp and plug ON/OFF controls.
- Live temperature display (updates whenever `TEMP:<value>` is received).
- Editable whole-number temperature limit, sent as `LIMIT:<number>`.
- Temperature alarm display from `ALARM:1` / `ALARM:0`.
- Door state from `DOOR:OPEN` / `DOOR:CLOSED`.
- Door opening/closing timestamps saved locally on the phone.
- `STATUS?` request button and ACK handling for lamp and plug.

## Bluetooth protocol

The app sends ASCII commands terminated by `\n`:

- `LAMP:1` / `LAMP:0`
- `PLUG:1` / `PLUG:0`
- `LIMIT:30` (example)
- `STATUS?`

The app reads newline-terminated ASCII messages:

- `TEMP:27.5`
- `DOOR:OPEN` or `DOOR:CLOSED`
- `ALARM:1` or `ALARM:0`
- `ACK:LAMP:1`, `ACK:LAMP:0`, `ACK:PLUG:1`, `ACK:PLUG:0`

The project description says the board replies to `STATUS?` with lamp, plug, door, temperature and alarm state, but it does not define the exact status-line syntax. This app currently expects a single line in this format:

`STATUS:LAMP:1,PLUG:0,DOOR:CLOSED,TEMP:27.5,ALARM:0`

If your firmware uses a different status response, update `parseStatus()` in `MainActivity.java` to match it (or share the firmware and I can adapt the parser).

## Pairing and running

1. Power the HC-05 and turn on Bluetooth on the Android phone.
2. In Android Bluetooth settings, pair with the HC-05. Common default PINs are `1234` or `0000` (use the PIN configured on your module).
3. Open this project in Android Studio.
4. Let Android Studio install the required Android Gradle Plugin and SDK platform (compile SDK 35).
5. Connect an Android phone with USB debugging enabled, or select an emulator (Bluetooth Classic hardware testing requires a real phone and HC-05).
6. Click **Run**. On Android 12+, grant the nearby Bluetooth permission when asked.
7. In the app, tap **Refresh**, select the paired HC-05, and tap **Connect**.

To create an APK in Android Studio: **Build → Build Bundle(s) / APK(s) → Build APK(s)**. The debug APK will be under `app/build/outputs/apk/debug/app-debug.apk`.

## Important hardware note

This app only sends low-voltage Bluetooth commands to the TM4C board. Do not connect mains voltage (220 V) directly to the phone, LaunchPad GPIO, or an exposed breadboard. Have the relay/mains wiring checked and enclosed by a qualified person; the manual lamp switch must remain wired as required by the project brief.
