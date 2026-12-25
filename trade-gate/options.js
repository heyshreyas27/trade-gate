const D = TRADE_GATE_DEFAULTS;
const $ = (id) => document.getElementById(id);
const lines = (t) => String(t || "").split("\n").map((x) => x.trim()).filter(Boolean);
const today = () => new Date().toLocaleDateString("en-CA");
let S = Object.assign({}, D);

// ---------- save + toast ----------
let toastT;
function toast(msg = "Saved") {
  const t = $("toast");
  t.textContent = msg;
  t.classList.add("show");
  clearTimeout(toastT);
  toastT = setTimeout(() => t.classList.remove("show"), 1200);
}
function save(patch) {
  Object.assign(S, patch);
  chrome.storage.sync.set(patch, () => toast());
}

// ---------- theme ----------
function applyTheme() {
  const light = S.theme === "light" ||
    (S.theme === "auto" && window.matchMedia("(prefers-color-scheme: light)").matches);
  document.documentElement.classList.toggle("light", light);
}

// ---------- segmented controls ----------
function seg(id) {
  const el = $(id);
  el.querySelectorAll("button").forEach((b) => {
    const on = b.dataset.v === S[id];
    b.classList.toggle("on", on);
    b.setAttribute("role", "radio");
    b.setAttribute("aria-checked", String(on));
    b.onclick = () => { save({ [id]: b.dataset.v }); seg(id); if (id === "theme") applyTheme(); };
  });
}

// ---------- rule list editor ----------
function ruleList(key) {
  const box = $(key);
  box.innerHTML = "";
  const items = lines(S[key]);
  const commit = () => {
    const vals = [...box.querySelectorAll("input")].map((i) => i.value.trim()).filter(Boolean);
    save({ [key]: vals.join("\n") });
  };
  items.forEach((text, i) => {
    const row = document.createElement("div");
    row.className = "ritem";
    row.innerHTML = `<span class="n">${i + 1}</span><input type="text" aria-label="Rule ${i + 1}">
      <button class="ghost" title="Move up" aria-label="Move up">↑</button>
      <button class="ghost danger" title="Remove" aria-label="Remove rule">✕</button>`;
    const input = row.querySelector("input");
    input.value = text;
    input.onchange = commit;
    const [up, del] = row.querySelectorAll("button");
    up.disabled = i === 0;
    up.onclick = () => { items.splice(i - 1, 0, items.splice(i, 1)[0]); save({ [key]: items.join("\n") }); ruleList(key); };
    del.onclick = () => {
      if (items.length <= 1) return toast("Keep at least one rule");
      items.splice(i, 1); save({ [key]: items.join("\n") }); ruleList(key);
    };
    box.appendChild(row);
  });
}
document.querySelectorAll("[data-add]").forEach((b) => {
  b.onclick = () => {
    const key = b.dataset.add;
    const box = $(key);
    const row = document.createElement("div");
    row.className = "ritem";
    row.innerHTML = `<span class="n">${box.children.length + 1}</span><input type="text" placeholder="Type a rule and press Enter">`;
    const input = row.querySelector("input");
    const commit = () => {
      const v = input.value.trim();
      if (!v) return row.remove();
      save({ [key]: [...lines(S[key]), v].join("\n") });
      ruleList(key);
    };
    input.onkeydown = (e) => { if (e.key === "Enter") commit(); if (e.key === "Escape") row.remove(); };
    input.onblur = commit;
    box.appendChild(row);
    input.focus();
  };
});

// ---------- plain fields ----------
const NUM = ["delaySeconds", "quickDelaySeconds", "maxTradesPerDay"];
const TEXT = ["triggers"];
function fields() {
  NUM.forEach((k) => { $(k).value = S[k]; $(k).onchange = () => save({ [k]: Math.max(0, Number($(k).value) || 0) }); });
  TEXT.forEach((k) => { $(k).value = S[k]; $(k).onchange = () => save({ [k]: $(k).value }); });
  $("sites").value = S.sites;
  $("allSites").checked = !!S.allSites;
  $("allSites").onchange = async () => {
    const on = $("allSites").checked;
    const ok = await syncAccess(S.sites, on);
    if (!ok) { $("allSites").checked = !on; return toast("Permission not granted"); }
    save({ allSites: on });
  };
}

// ---------- site access ----------
// Built-in brokers are covered by the manifest. Any other site needs Chrome's permission,
// then the gate script is registered for it.
const BUILTIN = lines(D.sites).map((d) => d.toLowerCase());
const cleanDomain = (d) => d.toLowerCase().replace(/^https?:\/\//, "").replace(/^\*\./, "").split("/")[0].trim();
function extraOrigins(sites, all) {
  if (all) return ["<all_urls>"];
  const extra = [...new Set(lines(sites).map(cleanDomain).filter((d) => d && !BUILTIN.includes(d)))];
  return extra.flatMap((d) => [`https://${d}/*`, `https://*.${d}/*`]);
}
async function syncAccess(sites, all) {
  const origins = extraOrigins(sites, all);
  if (origins.length) {
    // Must be the first await, so it still counts as part of the click.
    const ok = await chrome.permissions.request({ origins });
    if (!ok) return false;
  }
  try { await chrome.scripting.unregisterContentScripts({ ids: ["tg-extra"] }); } catch {}
  if (origins.length) {
    await chrome.scripting.registerContentScripts([{
      id: "tg-extra", matches: origins, js: ["defaults.js", "content.js"], runAt: "document_start", allFrames: true
    }]);
  }
  return true;
}
$("saveSites").onclick = async () => {
  const sites = lines($("sites").value).map(cleanDomain).filter(Boolean).join("\n");
  const ok = await syncAccess(sites, S.allSites);
  if (!ok) return toast("Permission not granted — new sites not saved");
  $("sites").value = sites;
  save({ sites });
};

function renderAll() {
  applyTheme();
  seg("theme");
  seg("mode");
  ruleList("rules");
  ruleList("quickRules");
  fields();
}

chrome.storage.sync.get(D, (s) => { S = s; renderAll(); });

$("reset").onclick = () => {
  if (!confirm("Reset all settings to defaults? Your activity log is kept.")) return;
  chrome.storage.sync.set(D, async () => {
    S = Object.assign({}, D);
    try { await chrome.scripting.unregisterContentScripts({ ids: ["tg-extra"] }); } catch {}
    renderAll();
    toast("Reset to defaults");
  });
};

// ---------- activity ----------
const COLS = ["date", "time", "button", "site", "mode", "rules"];
function renderLog() {
  chrome.storage.local.get({ log: [], skipped: {}, removed: {} }, ({ log, skipped, removed }) => {
    const d = today();
    const left = tradeGateRemovalsLeft(removed);
    const anyToday = log.some((t) => t.date === d);
    $("removeNote").textContent = !anyToday ? "" : left > 0
      ? `Order failed or was rejected? Use "Didn't go through" on today's trade so it doesn't count. ${left} removal(s) left today.`
      : `You've used today's ${TRADE_GATE_REMOVALS_PER_DAY} removals. They reset tomorrow.`;
    $("sTaken").textContent = log.filter((x) => x.date === d).length;
    $("sSkipped").textContent = skipped[d] || 0;
    $("sAll").textContent = Object.values(skipped).reduce((a, b) => a + b, 0);
    const tbody = $("log");
    tbody.innerHTML = "";
    $("empty").style.display = log.length ? "none" : "block";
    log.map((r, index) => ({ r, index })).reverse().slice(0, 100).forEach(({ r, index }) => {
      const tr = document.createElement("tr");
      const side = /^(BUY|LONG)/.test(r.button) ? "buy" : /^(SELL|SHORT)/.test(r.button) ? "sell" : "";
      [r.date, r.time, null, r.site, r.mode || "full"].forEach((v, i) => {
        const td = document.createElement("td");
        if (i === 2) {
          const b = document.createElement("span");
          b.className = "badge " + side;
          b.textContent = r.button;
          td.appendChild(b);
        } else td.textContent = v ?? "";
        tr.appendChild(td);
      });
      const act = document.createElement("td");
      if (r.date === d && left > 0) {
        const b = document.createElement("button");
        b.className = "ghost";
        b.textContent = "Didn't go through";
        b.onclick = () => {
          if (!confirm(`Remove ${tradeGateDescribe(r)}? It will no longer count toward today's limit. ${left - 1} removal(s) will be left today.`)) return;
          tradeGateRemoveAt(index, (ok) => { toast(ok ? "Trade removed" : "Can't remove it"); renderLog(); });
        };
        act.appendChild(b);
      }
      tr.appendChild(act);
      tbody.appendChild(tr);
    });
  });
}
renderLog();
chrome.storage.onChanged.addListener((c, area) => { if (area === "local") renderLog(); });

$("export").onclick = () => {
  chrome.storage.local.get({ log: [] }, ({ log }) => {
    const q = (v) => `"${String(v ?? "").replace(/"/g, '""')}"`;
    const csv = [COLS.join(","), ...log.map((r) => COLS.map((c) => q(r[c])).join(","))].join("\n");
    const a = document.createElement("a");
    a.href = URL.createObjectURL(new Blob([csv], { type: "text/csv" }));
    a.download = `trade-gate-log-${today()}.csv`;
    a.click();
  });
};

$("clear").onclick = () => {
  if (!confirm("Delete the whole activity log? This can't be undone.")) return;
  chrome.storage.local.set({ log: [], skipped: {}, removed: {} }, () => { renderLog(); toast("Log cleared"); });
};

