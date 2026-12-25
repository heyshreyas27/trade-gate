// Trade Gate content script.
// Catches real (trusted) clicks / Enter presses on Buy/Sell style buttons,
// blocks them, shows your rules, and replays the click only after every rule is ticked.
// The order itself (qty, price, SL, product) stays exactly as you entered it in the broker.
(() => {
  if (window.__tradeGateLoaded) return;
  window.__tradeGateLoaded = true;

  let S = Object.assign({}, TRADE_GATE_DEFAULTS);
  let gateOpen = false;
  let host = null;

  chrome.storage.sync.get(TRADE_GATE_DEFAULTS, (s) => { S = s; });
  chrome.storage.onChanged.addListener((changes, area) => {
    if (area !== "sync") return;
    for (const k in changes) S[k] = changes[k].newValue;
  });

  const lines = (txt) =>
    String(txt || "").split("\n").map((x) => x.trim()).filter(Boolean);

  function siteEnabled() {
    if (S.allSites) return true;
    const h = location.hostname.toLowerCase();
    return lines(S.sites).some((d) => {
      d = d.toLowerCase();
      return h === d || h.endsWith("." + d);
    });
  }

  function labelOf(el) {
    const t = el.innerText || el.value || el.getAttribute("aria-label") || "";
    return t.trim().replace(/\s+/g, " ").toLowerCase();
  }

  function isClickable(el) {
    // Side-switch tabs/toggles (Buy|Sell, Long|Short) are not order buttons.
    if (el.closest('[role=tab], [role=tablist], [role=radio], [role=switch], [aria-selected], label') ||
        el.matches('input[type=radio], input[type=checkbox]')) return false;
    if (el.matches('button, input[type=submit], input[type=button], [role=button], a')) return true;
    try { return getComputedStyle(el).cursor === "pointer"; } catch { return false; }
  }

  function matchesTrigger(el) {
    const txt = labelOf(el);
    if (!txt || txt.length > 40) return false;
    return lines(S.triggers).some((w) => {
      w = w.toLowerCase();
      return txt === w || txt.startsWith(w + " ");
    });
  }

  function findTrigger(node) {
    let el = node instanceof Element ? node : node && node.parentElement;
    for (let i = 0; el && i < 6; i++, el = el.parentElement) {
      if (el === host) return null;
      if (labelOf(el).length > 40) return null; // reached a big container
      if (isClickable(el) && matchesTrigger(el)) return el;
    }
    return null;
  }

  // ---------- event interception ----------
  const fromGate = (e) => host && (e.composedPath ? e.composedPath() : [e.target]).includes(host);

  function onClick(e) {
    if (!e.isTrusted || !siteEnabled() || fromGate(e)) return; // replayed clicks are untrusted → pass
    const trigger = findTrigger(e.composedPath ? e.composedPath()[0] : e.target);
    if (!trigger) return;
    e.preventDefault();
    e.stopImmediatePropagation();
    if (!gateOpen) openGate(trigger);
  }

  function onKey(e) {
    if (!e.isTrusted || e.key !== "Enter" || gateOpen || !siteEnabled()) return;
    const active = document.activeElement;
    if (!active || active === host) return;
    let trigger = findTrigger(active);
    if (!trigger) {
      const form = active.closest && active.closest("form");
      if (form) {
        trigger = [...form.querySelectorAll('button, input[type=submit], [role=button]')]
          .find((b) => isClickable(b) && matchesTrigger(b)) || null;
      }
    }
    if (!trigger) return;
    e.preventDefault();
    e.stopImmediatePropagation();
    openGate(trigger);
  }

  // Block press/release too, so apps that fire orders on pointerdown can't skip the gate.
  function onPress(e) {
    if (!e.isTrusted || !siteEnabled() || fromGate(e)) return;
    if (findTrigger(e.composedPath ? e.composedPath()[0] : e.target)) e.stopImmediatePropagation();
  }

  window.addEventListener("click", onClick, true);
  window.addEventListener("keydown", onKey, true);
  ["pointerdown", "mousedown", "pointerup", "mouseup"].forEach((t) =>
    window.addEventListener(t, onPress, true)
  );

  // ---------- storage ----------
  const today = () => new Date().toLocaleDateString("en-CA"); // YYYY-MM-DD
  const getLocal = (defs) => new Promise((r) => chrome.storage.local.get(defs, r));
  const setLocal = (obj) => new Promise((r) => chrome.storage.local.set(obj, r));

  // ---------- UI ----------
  const CSS = `
    :host { all: initial; }
    .wrap {
      --bg: #17171C; --card: #202027; --card-hi: #2A2A33; --text: #EDEDF2; --muted: #9B9BA8;
      --line: #30303A; --accent: #8B6FD6; --accent-hi: #9D84E0; --ok: #22C55E; --okbg: rgba(34,197,94,.12);
      --shadow: 0 24px 64px rgba(0,0,0,.5);
      position: fixed; inset: 0; z-index: 2147483647; background: rgba(8,8,12,.6); backdrop-filter: blur(3px);
      display: flex; align-items: center; justify-content: center;
      font: 14px/1.45 Inter, -apple-system, "Segoe UI", Roboto, system-ui, sans-serif; color: var(--text);
      -webkit-font-smoothing: antialiased;
    }
    .wrap.light {
      --bg: #FFFFFF; --card: #F4F4F7; --card-hi: #ECECF1; --text: #15151A; --muted: #6B6B78;
      --line: #E3E3EA; --okbg: rgba(34,197,94,.10); --shadow: 0 24px 64px rgba(20,20,40,.22);
    }
    .box { background: var(--bg); width: min(440px, 94vw); max-height: 92vh; overflow: auto; border-radius: 16px;
      box-shadow: var(--shadow); border: 1px solid var(--line); animation: pop .16s ease-out; }
    @keyframes pop { from { opacity: 0; transform: translateY(8px) scale(.98); } to { opacity: 1; transform: none; } }
    @media (prefers-reduced-motion: reduce) { .box { animation: none; } .fill { transition: none !important; } }
    .head { padding: 18px 20px 14px; border-bottom: 1px solid var(--line); }
    .row { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
    .title { font-size: 16px; font-weight: 650; letter-spacing: -.01em; margin: 0; }
    .pill { font-size: 12px; font-weight: 600; padding: 3px 10px; border-radius: 999px; white-space: nowrap; }
    .pill.buy { background: rgba(34,197,94,.14); color: #22C55E; }
    .pill.sell { background: rgba(239,68,68,.14); color: #EF4444; }
    .pill.neutral { background: var(--card-hi); color: var(--muted); }
    .sub { color: var(--muted); font-size: 12.5px; margin-top: 4px; }
    .progress { height: 4px; background: var(--card-hi); border-radius: 99px; margin-top: 14px; overflow: hidden; }
    .progress > i { display: block; height: 100%; width: 0; background: var(--accent); border-radius: 99px; transition: width .2s ease; }
    .progress.done > i { background: var(--ok); }
    .list { padding: 12px; display: flex; flex-direction: column; gap: 6px; }
    .rule { display: flex; align-items: center; gap: 12px; padding: 12px; border-radius: 12px; background: var(--card);
      cursor: pointer; border: 1px solid transparent; user-select: none; transition: background .12s, border-color .12s; outline: none; }
    .rule:hover { background: var(--card-hi); }
    .rule:focus-visible { border-color: var(--accent); }
    .rule.on { background: var(--okbg); }
    .tick { width: 20px; height: 20px; border-radius: 6px; border: 1.5px solid var(--muted); flex: none;
      display: grid; place-items: center; transition: all .12s; box-sizing: border-box; }
    .rule.on .tick { background: var(--ok); border-color: var(--ok); }
    .tick svg { width: 12px; height: 12px; opacity: 0; }
    .rule.on .tick svg { opacity: 1; }
    .txt { flex: 1; font-size: 14px; }
    kbd { font: 11px ui-monospace, "SF Mono", Consolas, monospace; color: var(--muted); border: 1px solid var(--line);
      border-bottom-width: 2px; border-radius: 5px; padding: 1px 6px; background: var(--bg); }
    .foot { padding: 12px 20px 18px; border-top: 1px solid var(--line); }
    .go { position: relative; overflow: hidden; width: 100%; border: 0; border-radius: 12px; padding: 13px 16px;
      font: 600 15px Inter, -apple-system, "Segoe UI", system-ui, sans-serif; cursor: pointer; color: #fff; background: var(--accent); }
    .go:hover:not(:disabled) { background: var(--accent-hi); }
    .go:disabled { background: var(--card-hi); color: var(--muted); cursor: not-allowed; }
    .go:focus-visible, .skip:focus-visible { outline: 2px solid var(--accent); outline-offset: 2px; }
    .go .fill { position: absolute; inset: 0 auto 0 0; width: 0; background: rgba(139,111,214,.25); transition: width 1s linear; }
    .go span { position: relative; }
    .skip { width: 100%; margin-top: 8px; background: none; border: 0; color: var(--muted); font: 500 13.5px Inter, system-ui, sans-serif;
      padding: 8px; border-radius: 10px; cursor: pointer; }
    .skip:hover { color: var(--text); background: var(--card); }
    .meta { display: flex; justify-content: space-between; margin-top: 12px; font-size: 12px; color: var(--muted); }
    .hint { text-align: center; font-size: 11.5px; color: var(--muted); margin-top: 10px; }
    .stop { padding: 28px 22px; text-align: center; }
    .stop .big { font-size: 40px; line-height: 1; margin-bottom: 12px; }
    .stop p { color: var(--muted); margin: 8px 0 18px; }
  `;

  const CHECK = '<svg viewBox="0 0 12 12" fill="none"><path d="M2.5 6.2l2.3 2.3 4.7-5" stroke="#fff" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/></svg>';
  const esc = (s) => String(s).replace(/[&<>"']/g, (c) =>
    ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));

  function isLight() {
    if (S.theme === "light") return true;
    if (S.theme === "dark") return false;
    return !!(window.matchMedia && window.matchMedia("(prefers-color-scheme: light)").matches);
  }

  async function openGate(trigger) {
    gateOpen = true;
    const prevFocus = document.activeElement;
    const { log = [], skipped = {}, removed = {} } = await getLocal({ log: [], skipped: {}, removed: {} });
    const d = today();
    const tradesToday = log.filter((x) => x.date === d).length;
    const skippedToday = skipped[d] || 0;
    const btnText = labelOf(trigger).toUpperCase();
    const side = /^(BUY|LONG)/.test(btnText) ? "buy" : /^(SELL|SHORT)/.test(btnText) ? "sell" : "neutral";
    const quick = S.mode === "quick";
    const rules = lines(quick ? S.quickRules : S.rules);
    const max = Number(S.maxTradesPerDay) || 0;
    let secs = Math.max(0, Number(quick ? S.quickDelaySeconds : S.delaySeconds) || 0);
    const totalSecs = secs;
    let timer = null;

    host = document.createElement("trade-gate");
    const root = host.attachShadow({ mode: "closed" });
    const style = document.createElement("style");
    style.textContent = CSS;
    root.appendChild(style);
    const wrap = document.createElement("div");
    wrap.className = "wrap" + (isLight() ? " light" : "");
    root.appendChild(wrap);
    (document.body || document.documentElement).appendChild(host);

    const close = () => {
      clearInterval(timer);
      host && host.remove();
      host = null;
      gateOpen = false;
      try { prevFocus && prevFocus.focus && prevFocus.focus(); } catch {}
    };

    async function skip() {
      const cur = (await getLocal({ skipped: {} })).skipped;
      cur[d] = (cur[d] || 0) + 1;
      await setLocal({ skipped: cur });
      close();
    }

    // Keep typing/clicks inside the gate from reaching the broker's own hotkeys.
    ["keyup", "keypress", "click", "mousedown", "mouseup", "pointerdown", "pointerup"].forEach((t) =>
      wrap.addEventListener(t, (e) => e.stopPropagation())
    );

    // A failed order shouldn't lock the user out: any of today's trades can be removed (3 a day).
    const removalsLeft = tradeGateRemovalsLeft(removed);
    const todays = tradeGateTodayTrades(log).slice(0, 6);

    // ---- daily limit reached ----
    if (max > 0 && tradesToday >= max) {
      wrap.innerHTML = `<div class="box" role="alertdialog" aria-modal="true" aria-labelledby="tg-t">
        <div class="stop"><div class="big">✋</div>
        <h2 class="title" id="tg-t">Daily limit reached</h2>
        <p>You've taken ${tradesToday} of ${max} trades today. The best trade now is no trade.</p>
        <button class="go" id="close"><span>Close</span></button>
        ${removalsLeft > 0 && todays.length ? `<p style="margin:18px 0 6px">A trade didn't go through? Remove it:</p>
        ${todays.map((x) => `<button class="skip undo" data-i="${x.index}" style="margin-top:4px;background:var(--card);text-align:left">
          ${esc(tradeGateDescribe(x.t))} <span style="float:right;color:var(--accent);font-weight:600">Remove</span></button>`).join("")}
        <div class="hint">${removalsLeft} removal(s) left today</div>` : ""}
        </div></div>`;
      const b = root.getElementById("close");
      b.onclick = skip;
      wrap.querySelectorAll(".undo").forEach((u) => {
        u.onclick = () => tradeGateRemoveAt(Number(u.dataset.i), (ok) => { close(); if (ok) openGate(trigger); });
      });
      wrap.addEventListener("keydown", (e) => {
        e.stopPropagation();
        if (e.key === "Escape" || e.key === "Enter") { e.preventDefault(); skip(); }
      });
      b.focus();
      return;
    }

    // ---- rules checklist ----
    wrap.innerHTML = `<div class="box" role="dialog" aria-modal="true" aria-labelledby="tg-t" aria-describedby="tg-s">
      <div class="head">
        <div class="row">
          <h2 class="title" id="tg-t">${quick ? "Quick check" : "Pre-trade check"}</h2>
          <span class="pill ${side}">${esc(btnText)}</span>
        </div>
        <div class="sub" id="tg-s">Confirm every rule before this order goes to ${esc(location.hostname)}.</div>
        <div class="progress" id="prog"><i></i></div>
      </div>
      <div class="list" role="group" aria-label="Trading rules">
        ${rules.map((r, i) => `
          <div class="rule" role="checkbox" aria-checked="false" tabindex="0" data-i="${i}">
            <span class="tick">${CHECK}</span>
            <span class="txt">${esc(r)}</span>
            ${i < 9 ? `<kbd>${i + 1}</kbd>` : ""}
          </div>`).join("")}
      </div>
      <div class="foot">
        <button class="go" id="go" disabled><i class="fill" id="fill"></i><span id="golabel"></span></button>
        <button class="skip" id="skip">Skip this trade</button>
        <div class="meta"><span>Trades today: ${tradesToday}${max ? " / " + max : ""}</span><span>Skipped today: ${skippedToday}</span></div>
        <div class="hint"><kbd>1</kbd>–<kbd>${Math.max(1, Math.min(rules.length, 9))}</kbd> tick · <kbd>Enter</kbd> confirm · <kbd>Esc</kbd> skip</div>
      </div>
    </div>`;

    const $ = (id) => root.getElementById(id);
    const rows = [...wrap.querySelectorAll(".rule")];
    const go = $("go");

    function update() {
      const done = rows.filter((r) => r.classList.contains("on")).length;
      const all = done === rows.length;
      const left = rows.length - done;
      $("prog").firstElementChild.style.width = (rows.length ? (done / rows.length) * 100 : 100) + "%";
      $("prog").classList.toggle("done", all);
      go.disabled = !(all && secs <= 0);
      $("golabel").textContent = !all
        ? `Confirm ${left} more rule${left === 1 ? "" : "s"}`
        : secs > 0 ? `Take a breath… ${secs}s` : "Confirm & place order";
      $("fill").style.width = totalSecs ? ((totalSecs - secs) / totalSecs) * 100 + "%" : "100%";
    }

    function toggle(row) {
      const on = !row.classList.contains("on");
      row.classList.toggle("on", on);
      row.setAttribute("aria-checked", String(on));
      update();
    }

    rows.forEach((r) => (r.onclick = () => toggle(r)));

    wrap.addEventListener("keydown", (e) => {
      e.stopPropagation();
      const k = e.key;
      const act = root.activeElement;
      if (k === "Escape") { e.preventDefault(); skip(); return; }
      if (/^[1-9]$/.test(k) && rows[Number(k) - 1]) { e.preventDefault(); toggle(rows[Number(k) - 1]); return; }
      if (k === " " && rows.includes(act)) { e.preventDefault(); toggle(act); return; }
      if (k === "ArrowDown" || k === "ArrowUp") {
        e.preventDefault();
        const i = rows.indexOf(act);
        const n = i < 0 ? 0 : k === "ArrowDown" ? Math.min(rows.length - 1, i + 1) : Math.max(0, i - 1);
        rows[n] && rows[n].focus();
        return;
      }
      if (k === "Enter" && act !== $("skip")) { e.preventDefault(); if (!go.disabled) confirm(); return; }
      if (k === "Tab") { // keep focus inside the dialog
        const f = [...rows, go, $("skip")].filter((x) => !x.disabled);
        const i = f.indexOf(act);
        e.preventDefault();
        f[(i + (e.shiftKey ? -1 : 1) + f.length) % f.length].focus();
      }
    });

    async function confirm() {
      clearInterval(timer);
      const cur = (await getLocal({ log: [] })).log;
      cur.push({
        date: d,
        time: new Date().toLocaleTimeString(),
        site: location.hostname,
        button: btnText,
        mode: quick ? "quick" : "full",
        rules: rows.length,
        ts: Date.now()
      });
      await setLocal({ log: cur.slice(-5000) });
      close();
      trigger.click(); // untrusted replay → reaches the broker with your order exactly as entered
    }

    go.onclick = () => { if (!go.disabled) confirm(); };
    $("skip").onclick = skip;

    if (secs > 0) {
      timer = setInterval(() => {
        secs--;
        update();
        if (secs <= 0) clearInterval(timer);
      }, 1000);
    }
    update();
    (rows[0] || go).focus();
  }
})();
