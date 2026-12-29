/* Overlay controller. Called from Android (OverlayService) via evaluateJavascript. */
(() => {
  const el = document.getElementById('overlayRig');
  let dp = 150;      // current overlay width in dp (set by the native side)
  let state = 'idle';

  const draw = () => window.PongRig.setRig(el, state, dp < 96); // <96dp → Mini-Head

  window.PongHud = {
    setSize(v) { dp = Number(v) || dp; draw(); },
    setState(s) { state = s; draw(); }
  };
  draw();
})();
