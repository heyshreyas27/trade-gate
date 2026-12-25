// Shared default settings (used by content.js and options.js).
// List fields are stored as text, one item per line.
var TRADE_GATE_DEFAULTS = {
  rules: [
    "This setup is in my written playbook",
    "Higher timeframe trend agrees with this trade",
    "Stop loss is decided before entry",
    "Position size is within my risk limit",
    "I'm not chasing a move that already ran (no FOMO)",
    "I'm not revenge trading after a loss"
  ].join("\n"),
  // "full" = all rules above, "quick" = short list below (for scalping)
  mode: "full",
  quickRules: [
    "Stop loss is decided",
    "Not chasing (no FOMO)",
    "Not revenge trading"
  ].join("\n"),
  delaySeconds: 5,
  quickDelaySeconds: 2,
  maxTradesPerDay: 5,
  theme: "auto", // auto | dark | light
  triggers: [
    "buy",
    "sell",
    "long",
    "short",
    "buy / long",
    "sell / short",
    "place order",
    "place buy order",
    "place sell order",
    "submit order",
    "confirm order",
    "buy now",
    "sell now"
  ].join("\n"),
  sites: [
    "kite.zerodha.com",
    "upstox.com",
    "groww.in",
    "dhan.co",
    "angelone.in",
    "fyers.in",
    "5paisa.com",
    "icicidirect.com",
    "tradingview.com",
    "delta.exchange"
  ].join("\n"),
  allSites: false
};

// ---------- removing a trade that didn't go through ----------
// Trade Gate can't see whether the broker accepted an order, so the latest trade can be removed:
// only within 10 minutes of confirming it, and at most 2 times a day. (Same rule as the Android app.)
var TRADE_GATE_REMOVE_MINUTES = 10;
var TRADE_GATE_REMOVALS_PER_DAY = 2;

function tradeGateToday() { return new Date().toLocaleDateString("en-CA"); }

function tradeGateRemovalsLeft(removed) {
  return TRADE_GATE_REMOVALS_PER_DAY - ((removed || {})[tradeGateToday()] || 0);
}

/** The latest trade if it can still be removed, else null. */
function tradeGateRemovable(log, removed) {
  if (tradeGateRemovalsLeft(removed) <= 0 || !log || !log.length) return null;
  const last = log[log.length - 1];
  if (!last || last.date !== tradeGateToday() || !last.ts) return null;
  if (Date.now() - last.ts > TRADE_GATE_REMOVE_MINUTES * 60 * 1000) return null;
  return last;
}

/** Removes the latest trade if allowed. Calls done(true/false). */
function tradeGateRemoveLast(done) {
  chrome.storage.local.get({ log: [], removed: {} }, ({ log, removed }) => {
    if (!tradeGateRemovable(log, removed)) return done && done(false);
    const d = tradeGateToday();
    removed[d] = (removed[d] || 0) + 1;
    chrome.storage.local.set({ log: log.slice(0, -1), removed }, () => done && done(true));
  });
}

function tradeGateDescribe(t) {
  return `${t.button} on ${t.site} at ${String(t.time).slice(0, 5)}`;
}
