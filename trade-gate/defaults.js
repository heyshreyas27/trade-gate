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
