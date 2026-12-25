# Trade Gate

A Chrome extension that stops every Buy / Sell / Long / Short click on your broker until you tick each of your trading rules. Then the order goes through exactly as you entered it.

Built to stop FOMO and half-thought trades. Works on Dhan, Delta Exchange, TradingView, Zerodha Kite, Upstox, Groww and other web platforms.

## Features
- Rules checklist before every order (Full mode, and a short Quick mode for scalping)
- Cool-off timer before the confirm button unlocks
- Daily trade limit
- Activity log (taken and skipped trades) with CSV export
- Keyboard: `1`–`9` tick, `Enter` confirm, `Esc` skip
- Dark, light or auto theme
- Exit / square-off buttons are never blocked

## Install
1. Open `chrome://extensions` and turn on **Developer mode**.
2. Click **Load unpacked** and choose the `trade-gate` folder.
3. Click the extension icon → **Edit rules & settings** and add your own rules.

## Add a broker
Settings → Advanced: add the broker's domain, and the exact text of its order button if it isn't caught.
