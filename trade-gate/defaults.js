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

// ---------- removing trades that didn't go through ----------
// Trade Gate can't see whether the broker accepted an order, so any of today's trades can be
// removed, at most 3 times a day. Past days are never changed. (Same rule as the Android app.)
var TRADE_GATE_REMOVALS_PER_DAY = 3;

function tradeGateToday() { return new Date().toLocaleDateString("en-CA"); }

function tradeGateRemovalsLeft(removed) {
  return TRADE_GATE_REMOVALS_PER_DAY - ((removed || {})[tradeGateToday()] || 0);
}

/** Today's trades with their index in the log, newest first. */
function tradeGateTodayTrades(log) {
  const d = tradeGateToday();
  return (log || []).map((t, index) => ({ t, index })).filter((x) => x.t && x.t.date === d).reverse();
}

/** Removes the trade at `index` if it's from today and removals are left. Calls done(true/false). */
function tradeGateRemoveAt(index, done) {
  chrome.storage.local.get({ log: [], removed: {} }, ({ log, removed }) => {
    const d = tradeGateToday();
    if (tradeGateRemovalsLeft(removed) <= 0 || !log[index] || log[index].date !== d) return done && done(false);
    removed[d] = (removed[d] || 0) + 1;
    log.splice(index, 1);
    chrome.storage.local.set({ log, removed }, () => done && done(true));
  });
}

function tradeGateDescribe(t) {
  return `${t.button} on ${t.site} at ${String(t.time).slice(0, 5)}`;
}
