# Trade Gate for Android

Covers the Buy / Sell / Long / Short buttons in the broker apps you choose with a "🔒 Check rules" shield. Tap it, tick every rule, wait a few seconds, and Trade Gate taps the real button for you. Your order stays exactly as you entered it.

Native Kotlin, no third-party libraries, no internet permission.

## How it works
- An Accessibility Service reads button labels in the selected apps only.
- Android can't cancel a tap, so Trade Gate draws a shield over the order button instead.
- After you confirm, the shield steps aside for 2.5 seconds and the button is tapped (or swiped, for "swipe to buy" buttons) with an accessibility gesture.

## Build
```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat assembleDebug
```
APK: `app/build/outputs/apk/debug/app-debug.apk`

## Install on your phone
1. Copy the APK to the phone (USB, Google Drive or WhatsApp to yourself) and open it. Allow installing from that source if asked.
2. Open Trade Gate → **Turn on** → Accessibility → Trade Gate → turn it on.
3. Android 13+ may say **Restricted setting** for sideloaded apps: open App info → ⋮ → **Allow restricted settings**, then turn it on again.
4. Check that your broker apps are ticked under **Broker apps**.

Or with USB debugging on: `adb install -r app/build/outputs/apk/debug/app-debug.apk`

## Known limits
- Buttons drawn inside a chart canvas, or with no accessibility label, can't be found. Add their exact text under **Button words**.
- Side-switch tabs with the same text as an order button might get covered. Tell us which app.
- Google Play restricts Accessibility apps that aren't for accessibility. This build is for sideloading.
