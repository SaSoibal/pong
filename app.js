/* =========================================================
   PONG — mobile floating AI assistant (prototype)
   - Pong rig: SVG state machine (idle, listening, thinking,
     speaking, scanning, waving, success, blocked)
   - Full-Body (>=96dp) <-> Mini-Head (<96dp) morph, 200ms
   - Local redaction pass before anything leaves the device
   ========================================================= */
(() => {
'use strict';

const $  = (s, r = document) => r.querySelector(s);
const $$ = (s, r = document) => [...r.querySelectorAll(s)];
const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
const esc = (s) => String(s).replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const rnd = (a, b) => a + Math.random() * (b - a);

/* ---------- Clock ---------- */
function tick() {
  const d = new Date();
  $('#clock').textContent = d.toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' });
}
tick(); setInterval(tick, 15000);

/* ---------- Toast ---------- */
let toastTimer;
function toast(msg) {
  const t = $('#toast');
  t.textContent = msg;
  t.classList.add('show');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => t.classList.remove('show'), 1900);
}

const { setRig, initRigs } = window.PongRig;

/* =========================================================
   NAVIGATION
   ========================================================= */
const TAB_OF = { dashboard: 'home', rules: 'rules', engine: 'capabilities', privacy: 'privacy', hud: 'settings' };

function go(name) {
  const target = $('#s-' + name);
  if (!target) return;
  $$('.screen').forEach(s => s.classList.toggle('active', s === target));
  target.scrollTop = 0;
  $('#phone').classList.toggle('has-tabs', name in TAB_OF);
  $$('#tabbar button').forEach(b => b.classList.toggle('on', b.dataset.tab === TAB_OF[name]));
  if (name === 'hud') requestAnimationFrame(layoutHud);
}

document.addEventListener('click', (e) => {
  const tab = e.target.closest('[data-tab-go]');
  if (tab) return go(tab.dataset.tabGo);
  const g = e.target.closest('[data-go]');
  if (g) go(g.dataset.go);
});

/* =========================================================
   1. WELCOME — 3-slide tour
   ========================================================= */
const SLIDES = [
  { state: 'waving',   text: 'A companion that floats across any app to help you search, summarize, and automate.', extra: [] },
  { state: 'scanning', text: 'Movable & resizable: drag Pong anywhere on screen and size it to fit your workflow.', extra: ['Resizable & Movable', 'Works on any app & activity'] },
  { state: 'speaking', text: 'Powered by a Gemini agent with configurable controls: models, triggers, and permissions.', extra: ['Gemini Pro · Smart', 'Custom triggers', 'App permissions'] },
];
let slideIdx = 0;

function goSlide(i) {
  slideIdx = clamp(i, 0, SLIDES.length - 1);
  const s = SLIDES[slideIdx];
  setRig($('#welcomeRig'), s.state, false);
  $('#slideText').textContent = s.text;
  $('#slideCount').textContent = `${slideIdx + 1} of ${SLIDES.length}`;
  $$('.slide-dots .dot').forEach((d, k) => d.classList.toggle('on', k === slideIdx));
  $('#slideExtra').innerHTML = s.extra.map(t => `<span class="tag">${esc(t)}</span>`).join('');
  $('#heroStage').dataset.slide = String(slideIdx);
}

function initWelcome() {
  $$('.slide-dots .dot').forEach(d => d.addEventListener('click', () => goSlide(+d.dataset.slide)));
  // swipe between slides
  let x0 = null;
  const stage = $('#heroStage');
  stage.addEventListener('touchstart', e => { x0 = e.touches[0].clientX; }, { passive: true });
  stage.addEventListener('touchend', e => {
    if (x0 == null) return;
    const dx = e.changedTouches[0].clientX - x0;
    if (Math.abs(dx) > 40) goSlide(slideIdx + (dx < 0 ? 1 : -1));
    x0 = null;
  });
  goSlide(0);
}

/* =========================================================
   2. DASHBOARD
   ========================================================= */
/* Native bridge (Android app only). Undefined in a normal browser. */
const native = window.PongAndroid || null;

function startFloating(power) {
  if (!native) return true;
  if (!native.hasOverlayPermission()) {
    native.requestOverlayPermission();
    power.checked = false;
    toast('Allow “Display over other apps” for Pong, then turn it on again');
    return false;
  }
  native.startOverlay();
  return true;
}

function initDashboard() {
  const power = $('#hudPower');
  const heroRig = $('#s-dashboard .hero-rig-wrap .rig');
  const sync = () => {
    const on = power.checked;
    $('#liveDot').classList.toggle('off', !on);
    $('#liveText').textContent = on ? 'Active & Floating • Connected to Gemini' : 'Paused • Floating HUD off';
    $('#heroTitle').textContent = on ? 'Pong is Active' : 'Pong is Paused';
    $('#heroSub').textContent = on ? 'Floating HUD: ON (Enabled)' : 'Floating HUD: OFF (Disabled)';
    setRig(heroRig, on ? 'waving' : 'idle', false);
  };
  power.addEventListener('change', () => {
    if (power.checked) {
      if (startFloating(power)) toast('Pong is floating over your apps');
    } else if (native) {
      native.stopOverlay();
      toast('Pong stopped');
    } else {
      toast('Pong paused');
    }
    sync();
  });
  $('#launchWidget').addEventListener('click', () => {
    if (!power.checked) { power.checked = true; if (!startFloating(power)) { sync(); return; } }
    sync();
  });
  if (native && native.isOverlayRunning()) power.checked = true;
  sync();
}

/* =========================================================
   3. FLOATING HUD — drag, resize, LOD morph
   ========================================================= */
const HUD = { x: 58, y: 70, w: 150, h: 180 };
const HUD_DEFAULT = { ...HUD };
const RATIO = 1.2; // height = width * 1.2
const MINI_BELOW = 96; // dp
let hudDrag = null;
let hudMoved = false;

const hudEls = () => ({ stage: $('#hudStage'), box: $('#hudBox'), pong: $('#hudPong') });

function stageSize() {
  const { stage } = hudEls();
  return { sw: stage.clientWidth || 340, sh: stage.clientHeight || 370 };
}

function renderHud() {
  const { box, pong } = hudEls();
  const { sw, sh } = stageSize();
  HUD.w = clamp(HUD.w, 40, Math.min(260, sw - 8));
  HUD.h = Math.round(HUD.w * RATIO);
  HUD.x = clamp(HUD.x, 0, Math.max(0, sw - HUD.w));
  HUD.y = clamp(HUD.y, 0, Math.max(0, sh - HUD.h));
  box.style.left = HUD.x + 'px';
  box.style.top = HUD.y + 'px';
  box.style.width = HUD.w + 'px';
  box.style.height = HUD.h + 'px';

  const dp = Math.round(HUD.w); // 1 css px == 1 dp in the prototype
  const mini = dp < MINI_BELOW;
  setRig(pong, 'idle', mini);

  const pct = Math.round((HUD.w / 220) * 100);
  const name = dp < 96 ? 'Mini' : dp < 140 ? 'Small' : dp < 190 ? 'Medium' : 'Large';
  $('#sizeLabel').textContent = `${name} (${pct}%)`;
  $('#sizeSlider').value = clamp(Math.round(HUD.w), 40, 220);
  $('#hudSizeTag').textContent = `${dp} × ${HUD.h}`;
  $('#lodLabel').textContent = mini ? 'MINI-HEAD' : 'FULL-BODY';
  $('#lodHint').textContent = mini
    ? `Head & antennas only, eyes active (< ${MINI_BELOW} dp)`
    : `Torso, arms & legs visible (≥ ${MINI_BELOW} dp)`;
  $('#pillCollapse').querySelector('use').setAttribute('href', mini ? '#i-expand' : '#i-collapse');
}

function layoutHud() { renderHud(); }

/* The native overlay is a fixed-size floating head; HUD size only applies to the web preview. */
function syncNativeSize() {}

function initHud() {
  const { box, stage } = hudEls();

  box.addEventListener('pointerdown', (e) => {
    const corner = e.target.dataset && e.target.dataset.corner;
    hudDrag = { x: e.clientX, y: e.clientY, bx: HUD.x, by: HUD.y, bw: HUD.w, bh: HUD.h, corner };
    hudMoved = false;
    box.setPointerCapture(e.pointerId);
    box.classList.add('dragging');
  });

  box.addEventListener('pointermove', (e) => {
    if (!hudDrag) return;
    const dx = e.clientX - hudDrag.x, dy = e.clientY - hudDrag.y;
    hudMoved = true;
    const { sw, sh } = stageSize();
    if (!hudDrag.corner) {
      HUD.x = clamp(hudDrag.bx + dx, 0, sw - HUD.w);
      HUD.y = clamp(hudDrag.by + dy, 0, sh - HUD.h);
    } else {
      const c = hudDrag.corner;
      const grow = c.includes('e') ? dx : -dx;           // width change (east grows right, west grows left)
      const nw = clamp(hudDrag.bw + grow, 40, 260);
      HUD.w = nw;
      HUD.h = Math.round(nw * RATIO);
      if (c.includes('w')) HUD.x = hudDrag.bx + (hudDrag.bw - nw);
      if (c.includes('n')) HUD.y = hudDrag.by + (hudDrag.bh - HUD.h);
    }
    renderHud();
  });

  const endDrag = () => {
    if (!hudDrag) return;
    syncNativeSize();
    const wasMove = !hudDrag.corner && hudMoved;
    hudDrag = null;
    box.classList.remove('dragging');
    if (wasMove && $('#dockToggle').checked) {
      const { sw } = stageSize();
      HUD.x = (HUD.x + HUD.w / 2 < sw / 2) ? 6 : sw - HUD.w - 6; // dock to nearest edge
      renderHud();
      toast('Docked to edge');
    }
  };
  box.addEventListener('pointerup', endDrag);
  box.addEventListener('pointercancel', endDrag);

  // Tools pill
  $('#pillSettings').addEventListener('click', () => $('#s-hud .sheet-card').scrollIntoView({ behavior: 'smooth', block: 'start' }));
  $('#pillCollapse').addEventListener('click', () => {
    HUD.w = HUD.w < MINI_BELOW ? 150 : 80;
    renderHud();
  });

  // Sliders & toggles
  $('#sizeSlider').addEventListener('input', (e) => { HUD.w = +e.target.value; renderHud(); syncNativeSize(); });
  $('#alphaSlider').addEventListener('input', (e) => {
    const v = +e.target.value;
    $('#alphaLabel').textContent = v + '%';
    $('#hudBody').style.opacity = (v / 100).toFixed(2);
  });
  $('#clickToggle').addEventListener('change', (e) => {
    box.classList.toggle('through', e.target.checked);
    toast(e.target.checked ? 'Click-through on: taps pass to the app below' : 'Click-through off');
  });
  $('#dockToggle').addEventListener('change', (e) => toast(e.target.checked ? 'Dock-on-Idle: snaps to edges' : 'Dock-on-Idle off'));

  $('#resetHud').addEventListener('click', () => {
    Object.assign(HUD, HUD_DEFAULT);
    $('#alphaSlider').value = 85; $('#alphaLabel').textContent = '85%';
    $('#hudBody').style.opacity = '0.85';
    $('#clickToggle').checked = false; box.classList.remove('through');
    renderHud();
    toast('HUD reset');
  });
  $('#hudBody').style.opacity = '0.85';

  window.addEventListener('resize', () => { if ($('#s-hud').classList.contains('active')) renderHud(); });
}

/* =========================================================
   4. CONTEXT DETECTION
   ========================================================= */
const CTX_ANSWERS = {
  compare:  { title: 'Compare Price',         text: 'Demo: Best Buy $49.99 (in stock) · Amazon $52.40 · eBay $44.90 (used, like new). Prices here dropped about 9% over the last 30 days.' },
  reviews:  { title: 'Summarize Reviews',     text: 'Demo summary of 1,200 reviews (4.6★): praised for cushioning, fit and value. Common note: runs a little narrow, so many reviewers suggest sizing up.' },
  coupons:  { title: 'Find Active Coupons',   text: 'Demo: $19.99 off orders over $100 (ends Sunday) and free shipping at checkout. Pong can apply the best one for you.' },
  specs:    { title: 'Product Specs',         text: 'Demo specs: lightweight mesh upper, 8 mm cushioned midsole, neutral road-running support, 9.5 oz at US men’s 9.' },
};

/** Local, on-device redaction pass. Runs before any text leaves the phone. */
const REDACT_RULES = [
  { label: 'card',     re: /\b(?:\d[ -]?){13,16}\b/g },
  { label: 'SSN',      re: /\b\d{3}-\d{2}-\d{4}\b/g },
  { label: 'OTP',      re: /\b\d{6}\b/g },
  { label: 'email',    re: /[\w.+-]+@[\w-]+\.[\w.]+/g },
  { label: 'password', re: /\b(password|passcode|pin)\s*[:=]?\s*\S+/gi },
];
let keywords = ['API key', 'Project Atlas'];

function redactOn() {
  const t = $('#s-privacy .toggle-row input');
  return !t || t.checked;
}

function sanitize(text) {
  const hits = [];
  let out = text;
  if (redactOn()) {
    for (const r of REDACT_RULES) {
      out = out.replace(r.re, () => { hits.push(r.label); return `[${r.label.toUpperCase()}]`; });
    }
  }
  for (const kw of keywords) {
    const re = new RegExp(kw.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'), 'gi');
    out = out.replace(re, () => { hits.push('keyword'); return '[MASKED]'; });
  }
  return { out, hits };
}

let ctxTimers = [];
function showAnswer(title, body, sourceNote) {
  const box = $('#ctxAnswer');
  const rig = $('#ctxAnswer .rig');
  box.hidden = false;
  $('#ctxAnswerTitle').textContent = title;
  $('#ctxAnswerBody').textContent = 'Checking…';
  setRig(rig, 'thinking', true);
  ctxTimers.forEach(clearTimeout);
  ctxTimers = [
    setTimeout(() => { setRig(rig, 'speaking', true); $('#ctxAnswerBody').textContent = body; }, 900),
    setTimeout(() => setRig(rig, 'success', true), 3000),
    setTimeout(() => setRig(rig, 'idle', true), 4200),
  ];
  if (sourceNote) $('#ctxAnswer small').textContent = sourceNote;
  box.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
}

function initContext() {
  $$('#ctxPop [data-ctx]').forEach(b => b.addEventListener('click', () => {
    const a = CTX_ANSWERS[b.dataset.ctx];
    showAnswer(`Pong · ${a.title}`, a.text, 'Demo data for this prototype. Live results need a Gemini key.');
  }));

  const input = $('#ctxInput');
  const send = () => {
    const raw = input.value.trim();
    if (!raw) return;
    const { out, hits } = sanitize(raw);
    const note = $('#redactNote');
    if (hits.length) {
      note.hidden = false;
      note.textContent = `Redacted on-device before sending: ${[...new Set(hits)].join(', ')}`;
    } else {
      note.hidden = true;
    }
    showAnswer('Pong · Ask', `You asked: “${out}”. Prototype only: a live Gemini reply would come back here.`,
      'Prototype: no request was sent to Gemini.');
    input.value = '';
  };
  input.addEventListener('keydown', e => { if (e.key === 'Enter') send(); });
  $('#ctxMic').addEventListener('click', () => { go('voice'); });
}

/* =========================================================
   5. RULE BUILDER
   ========================================================= */
const RULES = [
  { id: 'maps', on: true,  title: 'When opening: Google Maps',       ico: 'M',  c: '#34A853', mode: 'Navigation & Travel Agent',       action: 'Extract address, find transit times & stops' },
  { id: 'mail', on: true,  title: 'When opening: Gmail / Slack',     ico: '✉',  c: '#EA4335', mode: 'Communication & Reply Drafter',   action: 'Suggest professional quick replies & summarize threads' },
  { id: 'shot', on: true,  title: 'When taking: Screenshot',         ico: '◎',  c: '#2EA6BB', mode: 'Multi-modal OCR Lens',            action: 'Extract text, recognize data, ask Gemini' },
  { id: 'clip', on: true,  title: 'When copying text to Clipboard',  ico: 'C',  c: '#5C6E7C', mode: 'Action Bridge',                   action: 'Offer translation / formatting / task creation' },
  { id: 'yt',   on: false, title: 'When viewing: YouTube / Video App', ico: '▶', c: '#E62117', mode: 'Learning & Fact-Check Agent',    action: 'Generate video key moments & takeaways' },
];
let customRuleN = 0;

function renderRules() {
  $('#ruleList').innerHTML = RULES.map(r => `
    <div class="card rule ${r.on ? '' : 'off'}">
      <div class="grow">
        <div class="rule-title"><span class="ico" style="--c:${r.c}">${esc(r.ico)}</span>${esc(r.title)}</div>
        <div class="rule-line"><b>Mode:</b> ${esc(r.mode)}</div>
        <div class="rule-line"><b>Action:</b> ${esc(r.action)}</div>
      </div>
      <label class="switch"><input type="checkbox" data-rule="${r.id}" ${r.on ? 'checked' : ''} aria-label="${esc(r.title)}"><span class="track"><span class="knob"></span></span></label>
    </div>`).join('');
}

function addRule() {
  customRuleN += 1;
  RULES.push({ id: 'c' + customRuleN, on: false, title: `When opening: Custom app ${customRuleN}`, ico: '+', c: '#2EA6BB', mode: 'Custom agent', action: 'Choose an app and a Gemini mode' });
  renderRules();
  toast('Custom trigger rule added');
}

function initRules() {
  renderRules();
  $('#ruleList').addEventListener('change', (e) => {
    const id = e.target.dataset.rule;
    const r = RULES.find(x => x.id === id);
    if (!r) return;
    r.on = e.target.checked;
    e.target.closest('.rule').classList.toggle('off', !r.on);
  });
  $('#addRuleBtn').addEventListener('click', addRule);
  $('#addRuleTop').addEventListener('click', addRule);
}

/* =========================================================
   6. GEMINI AGENT ENGINE
   ========================================================= */
function initEngine() {
  $$('#modelSeg button').forEach(b => b.addEventListener('click', () => {
    $$('#modelSeg button').forEach(x => x.classList.toggle('on', x === b));
    toast(`Model set to ${b.dataset.model}`);
  }));
  const depth = $('#depth');
  const labels = ['Low', 'Balanced', 'High'];
  depth.addEventListener('input', () => { $('#depthLabel').textContent = labels[+depth.value]; });
  $('#manageMemory').addEventListener('click', () => toast('Memory vault: 142 items (demo)'));
}

/* =========================================================
   7. PRIVACY
   ========================================================= */
function renderKeywords() {
  $('#kwCount').textContent = keywords.length
    ? `${keywords.length} keyword${keywords.length > 1 ? 's' : ''}: ${keywords.join(', ')}`
    : 'Add words to mask (e.g., API keys, private names)';
  $('#kwChips').innerHTML = keywords.map((k, i) =>
    `<span class="tag">${esc(k)} <button data-kw-del="${i}" aria-label="Remove ${esc(k)}" style="margin-left:4px;color:#6B7A88">×</button></span>`).join('');
}

function initPrivacy() {
  renderKeywords();
  $('#kwBtn').addEventListener('click', () => {
    const ed = $('#kwEditor');
    ed.hidden = !ed.hidden;
    if (!ed.hidden) $('#kwInput').focus();
  });
  const addKw = () => {
    const v = $('#kwInput').value.trim();
    if (!v) return;
    if (!keywords.includes(v)) keywords.push(v);
    $('#kwInput').value = '';
    renderKeywords();
    toast(`Masking “${v}”`);
  };
  $('#kwAdd').addEventListener('click', addKw);
  $('#kwInput').addEventListener('keydown', e => { if (e.key === 'Enter') addKw(); });
  $('#kwChips').addEventListener('click', (e) => {
    const b = e.target.closest('[data-kw-del]');
    if (!b) return;
    keywords.splice(+b.dataset.kwDel, 1);
    renderKeywords();
  });
  $('#manageEx').addEventListener('click', () => toast('Excluded: Banking, Password Manager, Incognito Browser'));
}

/* =========================================================
   8. WORKFLOWS
   ========================================================= */
let WF = [
  { id: 'w1', icon: 'i-calendar', title: 'Morning Briefing Routine', steps: ['Read top news', 'Summarize newsletters', 'Sync schedule to Calendar'], trig: 'Daily at 8:00 AM', trigIcon: 'i-clock', tag: 'Run daily', on: true },
  { id: 'w2', icon: 'i-scan', title: 'Screenshot to Expense', steps: ['Analyze receipt image', 'Extract merchant & total', 'Append to Google Sheets'], trig: 'On receipt screenshot detected', trigIcon: 'i-screen', tag: 'Vision AI', on: true },
  { id: 'w3', icon: 'i-edit', title: 'Research & Save Routine', steps: ['Extract article text', 'Summarize key points', 'Save to Notion / Notes'], trig: 'Custom floating shortcut', trigIcon: 'i-zap', tag: 'Manual trigger', on: true },
  { id: 'w4', icon: 'i-mail', title: 'Translate & Reply', steps: ['Detect foreign text', 'Translate to English', 'Draft reply in original language'], trig: 'On incoming message', trigIcon: 'i-mail', tag: 'Communication', on: false },
];
let wfN = 0;

function renderWF() {
  $('#wfList').innerHTML = WF.map(w => `
    <div class="card wf ${w.on ? '' : 'off'}">
      <div class="wf-head"><svg class="ic"><use href="#${w.icon}"/></svg><strong class="grow">${esc(w.title)}</strong></div>
      <div class="wf-flow">${w.steps.map(s => `<div>${esc(s)}</div>`).join('')}</div>
      <div class="wf-trig">
        <span><svg class="ic sm"><use href="#${w.trigIcon}"/></svg>Trigger: ${esc(w.trig)}</span>
        <label class="switch"><input type="checkbox" data-wf="${w.id}" ${w.on ? 'checked' : ''} aria-label="${esc(w.title)} enabled"><span class="track"><span class="knob"></span></span></label>
      </div>
      <div class="wf-foot">
        <span class="tag">${w.steps.length} steps • ${esc(w.tag)}</span>
        ${w.id.startsWith('c') ? `<button class="wf-del" data-wf-del="${w.id}">Delete</button>` : ''}
      </div>
    </div>`).join('');
}

function addWorkflow() {
  wfN += 1;
  WF.push({ id: 'c' + wfN, icon: 'i-workflow', title: `Custom Workflow ${wfN}`, steps: ['Capture screen', 'Ask Gemini', 'Save result'], trig: 'Manual trigger', trigIcon: 'i-zap', tag: 'Custom', on: true });
  renderWF();
  toast('Workflow created');
}

function initWorkflows() {
  renderWF();
  $('#wfList').addEventListener('change', (e) => {
    const w = WF.find(x => x.id === e.target.dataset.wf);
    if (!w) return;
    w.on = e.target.checked;
    e.target.closest('.wf').classList.toggle('off', !w.on);
  });
  $('#wfList').addEventListener('click', (e) => {
    const d = e.target.closest('[data-wf-del]');
    if (!d) return;
    WF = WF.filter(x => x.id !== d.dataset.wfDel);
    renderWF();
  });
  $('#addWorkflowBtn').addEventListener('click', addWorkflow);
  $('#addWorkflowTop').addEventListener('click', addWorkflow);
}

/* =========================================================
   9. VOICE CHAT (simulated conversation loop)
   ========================================================= */
const VOICE_Q = [
  'What are the key items on my screen right now?',
  'Compare these flight prices for me.',
  'Is my calendar free next Thursday?',
];
const VOICE_A = [
  'You have three flight options open. The cheapest is the 9:40 departure, and your calendar is clear that morning.',
  'I can compare the fares for those dates. Want me to open the price table?',
  'Yes, you are free next Thursday after 2 PM. Should I add a hold for the trip?',
];
let voiceBusy = false;
let voiceTimers = [];
let waveTimer = null;
let muted = false;
let qIdx = 0;

function setVoiceStatus(t) { $('#voiceStatus').textContent = t; }

function setWave(mode) {
  clearInterval(waveTimer);
  const bars = $$('#bigWave i');
  if (mode === 'idle') { bars.forEach(b => b.style.height = '6px'); return; }
  waveTimer = setInterval(() => {
    bars.forEach((b, i) => {
      const center = 1 - Math.abs(i - bars.length / 2) / (bars.length / 2);
      b.style.height = Math.round(rnd(6, 52) * (0.4 + center * 0.6)) + 'px';
    });
  }, 120);
}

function addMsg(cls, text) {
  const div = document.createElement('div');
  div.className = 'msg ' + cls;
  div.textContent = text;
  $('#chatVoice').appendChild(div);
  $('#s-voice').scrollTop = $('#s-voice').scrollHeight;
  return div;
}

function runTurn(userText, replyText) {
  if (voiceBusy) return;
  voiceBusy = true;
  voiceTimers.forEach(clearTimeout);
  $('#voiceMic').classList.add('live');
  $('#voiceRipple').classList.add('on');
  setRig($('#voiceRig'), 'listening', false);
  setVoiceStatus('Listening...');
  setWave('listen');

  voiceTimers = [
    setTimeout(() => {
      addMsg('user', userText);
      setRig($('#voiceRig'), 'thinking', false);
      setVoiceStatus('Thinking...');
      setWave('idle');
      var typing = addMsg('bot msg typing', 'Pong is thinking…');
    }, 1800),
    setTimeout(() => {
      $('#chatVoice .typing') && $('#chatVoice .typing').remove();
      addMsg('bot', replyText);
      setRig($('#voiceRig'), 'speaking', false);
      setVoiceStatus('Speaking...');
      setWave(muted ? 'idle' : 'speak');
    }, 3300),
    setTimeout(() => {
      setRig($('#voiceRig'), 'idle', false);
      setVoiceStatus('Tap the mic to talk again');
      $('#voiceMic').classList.remove('live');
      $('#voiceRipple').classList.remove('on');
      setWave('idle');
      voiceBusy = false;
    }, 3300 + 2600),
  ];
}

function initVoice() {
  const wave = $('#bigWave');
  for (let i = 0; i < 28; i++) wave.appendChild(document.createElement('i'));
  setRig($('#voiceRig'), 'listening', false);
  setWave('listen');
  $('#voiceRipple').classList.add('on');

  $('#voiceMic').addEventListener('click', () => {
    if (muted) { toast('Mic is muted. Unmute with the left button first.'); return; }
    const q = VOICE_Q[qIdx % VOICE_Q.length], a = VOICE_A[qIdx % VOICE_A.length];
    qIdx++;
    runTurn(q, a);
  });

  $$('[data-voice-chip]').forEach(b => b.addEventListener('click', () => {
    if (muted) { toast('Mic is muted'); return; }
    const q = b.dataset.voiceChip;
    runTurn(q, `On it: ${q.toLowerCase()}. This is a prototype reply. Gemini would handle this live.`);
  }));

  $('#voiceMute').addEventListener('click', (e) => {
    muted = !muted;
    e.currentTarget.classList.toggle('active', muted);
    e.currentTarget.setAttribute('aria-label', muted ? 'Unmute mic' : 'Mute mic');
    toast(muted ? 'Mic muted' : 'Mic on');
  });
  $('#voiceKeys').addEventListener('click', () => go('context'));
  $('#voiceSpeaker').addEventListener('click', (e) => {
    const on = e.currentTarget.getAttribute('aria-label') === 'Speaker on';
    e.currentTarget.setAttribute('aria-label', on ? 'Speaker off' : 'Speaker on');
    e.currentTarget.querySelector('use').setAttribute('href', on ? '#i-mute' : '#i-speaker');
    toast(on ? 'Voice output off' : 'Voice output on');
  });
}

/* =========================================================
   BOOT
   ========================================================= */
function boot() {
  initRigs();
  initWelcome();
  initDashboard();
  initHud();
  initContext();
  initRules();
  initEngine();
  initPrivacy();
  initWorkflows();
  initVoice();
  layoutHud();
  window.PongApp = { go };
  go('welcome');
}

if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot);
else boot();

})();
