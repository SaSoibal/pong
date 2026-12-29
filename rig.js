/* Pong rig — shared by the web app and the Android overlay (hud.html). */
(() => {
'use strict';
const $$ = (s, r = document) => [...r.querySelectorAll(s)];

/* =========================================================
   PONG RIG
   ========================================================= */
const FULL_VB = '0 0 200 262';
const MINI_VB = '22 4 156 146';

const RIG_BODY = `
  <ellipse class="shadow" cx="100" cy="257" rx="46" ry="4.5"/>
  <ellipse class="thrust" cx="82" cy="250" rx="7" ry="3"/>
  <ellipse class="thrust" cx="118" cy="250" rx="7" ry="3"/>

  <g class="antenna">
    <path class="stem" d="M74 54 L60 24"/>
    <circle class="ripple" cx="58" cy="19" r="10"/>
    <circle class="ripple r2" cx="58" cy="19" r="10"/>
    <circle class="orb" cx="58" cy="19" r="7"/>
  </g>
  <g class="antenna">
    <path class="stem" d="M126 54 L140 24"/>
    <circle class="ripple" cx="142" cy="19" r="10"/>
    <circle class="ripple r2" cx="142" cy="19" r="10"/>
    <circle class="orb" cx="142" cy="19" r="7"/>
  </g>

  <rect class="neck" x="90" y="144" width="20" height="10" rx="3"/>

  <g class="torso">
    <rect class="torso-shell" x="56" y="152" width="88" height="66" rx="30"/>
    <path class="belly" d="M62 188 Q100 198 138 188 L138 206 Q138 216 126 216 L74 216 Q62 216 62 206Z"/>
    <rect class="badge" x="78" y="164" width="24" height="20" rx="6"/>
    <path class="badge-ink" d="M90 182 C82 176 80 172 82 169 C84 166 88 167 90 170 C92 167 96 166 98 169 C100 172 98 176 90 182Z"/>
    <rect class="badge" x="110" y="168" width="20" height="12" rx="3"/>
    <rect class="badge-ink" x="113" y="171" width="12" height="6" rx="1.5"/>
  </g>

  <g class="legs">
    <path class="limb-outer" d="M84 212 L82 234"/>
    <path class="limb-inner" d="M84 212 L82 234"/>
    <circle class="joint" cx="82" cy="234" r="6"/>
    <ellipse class="foot" cx="82" cy="246" rx="17" ry="9"/>
    <path class="sole" d="M68 252 Q82 258 96 252"/>
    <path class="limb-outer" d="M116 212 L118 234"/>
    <path class="limb-inner" d="M116 212 L118 234"/>
    <circle class="joint" cx="118" cy="234" r="6"/>
    <ellipse class="foot" cx="118" cy="246" rx="17" ry="9"/>
    <path class="sole" d="M104 252 Q118 258 132 252"/>
  </g>

  <g class="head">
    <rect class="pod" x="27" y="84" width="18" height="34" rx="9"/>
    <circle class="pod-ring" cx="36" cy="101" r="5"/>
    <rect class="pod" x="155" y="84" width="18" height="34" rx="9"/>
    <circle class="pod-ring" cx="164" cy="101" r="5"/>
    <rect class="head-shell" x="40" y="48" width="120" height="98" rx="46"/>
    <rect class="cap" x="78" y="54" width="44" height="9" rx="4.5"/>
    <rect class="visor" x="52" y="70" width="96" height="62" rx="28"/>
    <path class="glare" d="M64 81 Q70 76 82 75"/>
    <g class="face"></g>
  </g>

  <g class="arm arm-l">
    <path class="limb-outer" d="M56 162 L56 210"/>
    <path class="limb-inner" d="M56 162 L56 210"/>
    <circle class="joint" cx="56" cy="186" r="5"/>
    <ellipse class="hand" cx="56" cy="218" rx="7" ry="8"/>
  </g>
  <g class="arm arm-r">
    <path class="limb-outer" d="M144 162 L144 210"/>
    <path class="limb-inner" d="M144 162 L144 210"/>
    <circle class="joint" cx="144" cy="186" r="5"/>
    <ellipse class="hand" cx="144" cy="218" rx="7" ry="8"/>
    <circle class="scope-ring" cx="144" cy="230" r="10"/>
    <circle class="scope" cx="144" cy="230" r="4.5"/>
  </g>
`;

/** Visor face per state — eyes, mouth, and overlays drawn inside the visor. */
function faceSVG(state) {
  switch (state) {
    case 'listening':
      return `
        <circle class="eye" cx="80" cy="100" r="8.5"/><circle class="eye" cx="120" cy="100" r="8.5"/>
        <circle class="glint" cx="83" cy="97" r="2.4"/><circle class="glint" cx="123" cy="97" r="2.4"/>
        <path class="smile" d="M94 119 Q100 125 106 119"/>`;
    case 'thinking':
      return `
        <rect class="bar" x="68" y="96" width="24" height="6" rx="3" transform="rotate(-6 80 99)"/>
        <rect class="bar" x="108" y="96" width="24" height="6" rx="3" transform="rotate(6 120 99)"/>
        <path class="flat" d="M94 121 H106"/>
        <g class="ring"><circle cx="134" cy="82" r="5.5"/></g>`;
    case 'speaking': {
      let bars = '';
      for (let i = 0; i < 10; i++) {
        bars += `<rect class="wbar" x="${60 + i * 9}" y="108" width="4" height="20" rx="2" style="animation-delay:${(i * 0.08).toFixed(2)}s"/>`;
      }
      return `<circle class="eye" cx="80" cy="94" r="4.5"/><circle class="eye" cx="120" cy="94" r="4.5"/>${bars}`;
    }
    case 'scanning':
      return `
        <ellipse class="narrow" cx="80" cy="100" rx="8" ry="3.5"/><ellipse class="narrow" cx="120" cy="100" rx="8" ry="3.5"/>
        <path class="flat" d="M94 120 H106"/>
        <rect class="scanline" x="56" y="74" width="88" height="2.5" rx="1"/>
        <path class="bracket" d="M58 80 V74 H64 M136 74 H142 V80 M142 122 V128 H136 M64 128 H58 V122"/>`;
    case 'blocked':
      return `
        <path class="x" d="M72 94 L88 108 M88 94 L72 108 M112 94 L128 108 M128 94 L112 108"/>
        <path class="frown" d="M92 124 Q100 116 108 124"/>`;
    case 'success':
      return `
        <path class="eye-arc" d="M68 104 Q80 86 92 104"/><path class="eye-arc" d="M108 104 Q120 86 132 104"/>
        <path class="smile" d="M86 116 Q100 134 114 116"/>`;
    default: // idle, waving
      return `
        <path class="eye-arc" d="M68 104 Q80 86 92 104"/><path class="eye-arc" d="M108 104 Q120 86 132 104"/>
        <path class="smile" d="M88 118 Q100 130 112 118"/>
        <path class="spark" d="M141 76 L142.5 80.5 L147 82 L142.5 83.5 L141 88 L139.5 83.5 L135 82 L139.5 80.5Z"/>`;
  }
}

/** Build the rig SVG once; afterwards only state/face/viewBox change. */
function setRig(el, state = 'idle', mini = false) {
  if (!el) return;
  const hadSvg = !!el.querySelector('svg');
  if (!hadSvg) {
    el.innerHTML = `<svg viewBox="${FULL_VB}" aria-hidden="true" focusable="false">${RIG_BODY}</svg>`;
  }
  const wasMini = el.classList.contains('mini');
  if (hadSvg && el.dataset.state === state && wasMini === mini) return;

  [...el.classList].filter(c => c.startsWith('s-')).forEach(c => el.classList.remove(c));
  el.classList.add('s-' + state);
  el.dataset.state = state;

  if (hadSvg && wasMini !== mini) {
    // 200ms squash-and-tuck morph between Full-Body and Mini-Head
    el.classList.remove('morph'); void el.offsetWidth; el.classList.add('morph');
    clearTimeout(el._morphT);
    el._morphT = setTimeout(() => el.classList.remove('morph'), 220);
  }
  el.classList.toggle('mini', !!mini);
  el.querySelector('svg').setAttribute('viewBox', mini ? MINI_VB : FULL_VB);
  el.querySelector('.face').innerHTML = faceSVG(state);
}

function initRigs() {
  $$('[data-rig]').forEach(el => setRig(el, el.dataset.rig, el.dataset.mini === '1'));
}


window.PongRig = { setRig, initRigs, FULL_VB, MINI_VB };
})();
