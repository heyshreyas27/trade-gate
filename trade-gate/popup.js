const $ = (id) => document.getElementById(id);
const today = () => new Date().toLocaleDateString("en-CA");

chrome.storage.sync.get(TRADE_GATE_DEFAULTS, (S) => {
  const light = S.theme === "light" || (S.theme === "auto" && matchMedia("(prefers-color-scheme: light)").matches);
  document.documentElement.classList.toggle("light", light);
  const max = Number(S.maxTradesPerDay) || 0;
  if (max) $("takenLbl").textContent = `Taken today (limit ${max})`;
  const paint = (v) => $("mode").querySelectorAll("button").forEach((b) => b.classList.toggle("on", b.dataset.v === v));
  paint(S.mode);
  $("mode").querySelectorAll("button").forEach((b) => (b.onclick = () => chrome.storage.sync.set({ mode: b.dataset.v }, () => paint(b.dataset.v))));
});

function paintCounts() {
  chrome.storage.local.get({ log: [], skipped: {}, removed: {} }, ({ log, skipped, removed }) => {
    $("taken").textContent = log.filter((x) => x.date === today()).length;
    $("skipped").textContent = skipped[today()] || 0;
    const left = tradeGateRemovalsLeft(removed);
    const any = tradeGateTodayTrades(log).length > 0;
    $("undo").style.display = any && left > 0 ? "block" : "none";
    $("undoHint").textContent = `Remove it in settings · ${left} removal(s) left today`;
  });
}
paintCounts();
$("undoBtn").onclick = () => chrome.runtime.openOptionsPage();

$("open").onclick = () => chrome.runtime.openOptionsPage();
