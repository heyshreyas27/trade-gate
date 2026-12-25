# Chrome Web Store listing — copy and paste

## Store listing tab
**Name:** Trade Gate — Pre-Trade Checklist

**Summary (max 132 chars):**
Tick your trading rules before every Buy/Sell order. Stops FOMO and impulse trades on your broker's website.

**Category:** Productivity → Tools (or Workflow & Planning)
**Language:** English

**Description:**
Most bad trades aren't bad analysis. They're FOMO, revenge, or a half-thought click.

Trade Gate puts your own trading rules between you and the order button. When you click Buy, Sell, Long or Short on your broker's website, a checklist of your rules appears. Tick every rule, wait a few seconds, and your order goes through exactly as you entered it. Skip it, and nothing is sent.

WHAT IT DOES
• Shows your rules before every order — you write them, you tick them
• Full mode for normal trading, Quick mode (2–4 rules) for scalping
• Cool-off timer before the confirm button unlocks
• Daily trade limit — when you hit it, you're done for the day
• Activity log of trades taken and trades skipped, with CSV export
• Keyboard friendly: 1–9 to tick, Enter to confirm, Esc to skip
• Dark, light or auto theme

WORKS WITH YOUR BROKER
Works on web trading platforms for stocks, index futures and options, and crypto. Comes set up for popular Indian and crypto web platforms and TradingView; add any other broker's website in settings. Trade Gate never touches your order — quantity, price, stop loss and product type stay exactly as you entered them.

EXITS STAY FAST
Exit and square-off buttons aren't gated by default, so you can get out quickly. You choose which button words open the checklist.

PRIVATE BY DESIGN
No accounts, no servers, no tracking. Your rules and log stay in your browser.

Trade Gate is a discipline tool. It is not investment advice and is not affiliated with any broker or exchange.

## Graphic assets (files in this folder)
- Store icon: store-icon-128.png
- Screenshots (1280×800): screenshot-1-gate-dark.png, screenshot-2-quick-light.png, screenshot-3-settings.png
- Small promo tile (440×280): promo-small-440x280.png

## Privacy practices tab
**Single purpose:**
Shows the user's own trading-rule checklist before an order button on a broker website is allowed to submit, to prevent impulsive trades.

**Permission justifications:**
- `storage`: Saves the user's rules, settings and local activity log.
- `scripting`: Lets the gate run on extra broker websites the user adds in settings, after the user grants permission for that site.
- Host permissions (built-in broker websites): The content script must run on the broker's order page to catch clicks on Buy/Sell/Long/Short buttons and show the checklist before the order is sent.
- Optional host permissions (`<all_urls>`): Requested only when the user adds a broker website that isn't built in, or turns on "Run on every website". Never requested automatically.

**Remote code:** No, I am not using remote code. All code is included in the package.

**Data usage:** Tick nothing in the data-collection list (the extension collects no user data; everything stays on the device). Then certify all three:
- I do not sell or transfer user data to third parties
- I do not use or transfer user data for purposes unrelated to the item's single purpose
- I do not use or transfer user data to determine creditworthiness or for lending purposes

**Privacy policy URL:** a public link to PRIVACY.md. The GitHub repo is private, so publish PRIVACY.md somewhere public first (public repo, GitHub Pages, or a public gist).
