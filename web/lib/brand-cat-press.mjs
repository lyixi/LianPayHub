export function bindBrandCatPress(cat, target) {
  const body = cat.querySelector(".brand-cat-press");
  const silhouette = cat.querySelector(".brand-cat-body");
  const earPose = cat.querySelector(".brand-cat-ear-pose");
  const thread = cat.querySelector(".brand-cat-pressed-thread");
  const paw = cat.querySelector(".brand-cat-paw");
  const tail = cat.querySelector(".brand-cat-tail-joint");
  const motion = matchMedia("(prefers-reduced-motion: reduce)");
  let pointer = null;
  let frame = 0;
  let depth = 0;
  let threadDepth = 0;
  let flex = 0;
  let idleTail;
  let earFrame = 0;

  function twitchEars() {
    if (motion.matches || document.hidden || cat.hasAttribute("data-press")) return;
    const start = performance.now();
    const beat = 110;

    function twitch(now) {
      const elapsed = Math.max(0, now - start);
      const index = Math.floor(elapsed / beat);
      if (index >= 3 || motion.matches || document.hidden) {
        silhouette.removeAttribute("visibility");
        earPose.removeAttribute("d");
        return;
      }
      const t = (elapsed % beat) / beat;
      const bend = Math.sin(2 * Math.PI * t) * Math.sin(Math.PI * t) ** 2 * [1, .8, .56][index];
      // Each frame starts from the current hover pose. Keep both ear roots fixed.
      const path = getComputedStyle(silhouette).d.match(/^path\("(.*)"\)$/)?.[1]
        ?? silhouette.getAttribute("d");
      let coordinate = 0;
      const offsets = {
        6: 13, 7: 5,   // Nearer ear tip.
        8: 9, 9: 3,
        16: 6, 17: 2,
        18: 15, 19: 6, // Taller ear tip.
        20: 10, 21: 3,
      };
      earPose.setAttribute("d", path.replace(/-?\d+(?:\.\d+)?/g, value =>
        String(Number(value) + (offsets[coordinate++] ?? 0) * bend)));
      silhouette.setAttribute("visibility", "hidden");
      earFrame = requestAnimationFrame(twitch);
    }

    earFrame = requestAnimationFrame(twitch);
  }

  const earTimer = setInterval(twitchEars, 7000);

  function paint(catY, threadY = catY, limbFlex = 0) {
    depth = catY;
    threadDepth = threadY;
    flex = limbFlex;
    body.setAttribute("transform", `translate(0 ${catY})`);
    const floor = 259 + threadY;
    thread.setAttribute("d", `M14 259 Q104 259 171 ${259 + threadY * .88}
      Q190 ${floor} 209 ${floor} H316
      Q335 ${floor} 350 ${259 + threadY * .88} Q440 259 503 259`);
    paw.setAttribute("transform", `rotate(${-limbFlex * 11} 350 270)`);
    tail.setAttribute("transform", `rotate(${limbFlex * 13} 397 278)`);
  }

  function clear() {
    cancelAnimationFrame(frame);
    pointer = null;
    depth = 0;
    threadDepth = 0;
    flex = 0;
    body.removeAttribute("transform");
    paw.removeAttribute("transform");
    tail.removeAttribute("transform");
    cat.removeAttribute("data-press");
    if (idleTail?.playState === "paused") idleTail.play();
    idleTail = undefined;
  }

  function start(event) {
    if (motion.matches || pointer !== null || !event.isPrimary || event.button !== 0 ||
        event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
    cancelAnimationFrame(frame);
    for (const animation of cat.getAnimations({ subtree: true })) {
      if (["brand-cat-land", "brand-cat-bounce", "brand-cat-draw"].includes(animation.animationName)) {
        animation.finish();
      }
    }
    pointer = event.pointerId;
    target.setPointerCapture(pointer);
    cat.setAttribute("data-press", "");
    const initial = depth;
    const initialThread = threadDepth;
    const initialFlex = flex;
    const startTime = performance.now();
    function compress(now) {
      const t = Math.max(0, now - startTime);
      const progress = .24 * (1 - Math.exp(-t / 48)) + .76 * (1 - Math.exp(-t / 430));
      const y = initial + (53 - initial) * progress;
      const join = Math.exp(-t / 58);
      paint(y, y + (initialThread - initial) * join, initialFlex * join);
      if (progress < .995) frame = requestAnimationFrame(compress);
    }
    paint(initial, initialThread, initialFlex);
    frame = requestAnimationFrame(compress);
  }

  function release(event) {
    if (event.pointerId !== pointer) return;
    pointer = null;
    cancelAnimationFrame(frame);
    if (motion.matches) return clear();
    const pressed = depth;
    const rope = threadDepth;
    const startingFlex = flex;
    const height = 11 + Math.max(0, pressed) * 1.05;
    const flight = 270 + Math.max(0, pressed) * 3;
    idleTail ??= cat.querySelector(".brand-cat-tail").getAnimations()
      .find(animation => animation.animationName === "brand-cat-flick");
    idleTail?.pause();
    const strength = Math.min(1, .25 + height / 85);
    const startTime = performance.now();
    function rebound(now) {
      const elapsed = Math.max(0, now - startTime);
      if (elapsed < 80) {
        const t = elapsed / 80;
        const compression = Math.cos(t * Math.PI / 2);
        paint(pressed * compression, rope * compression,
          startingFlex * (1 - t) + strength * .72 * Math.sin(t * Math.PI / 2));
      } else if (elapsed < 80 + flight) {
        const t = (elapsed - 80) / flight;
        const follow = strength * (.72 * Math.cos(Math.PI * t) - .25 * Math.sin(Math.PI * t));
        paint(-4 * height * t * (1 - t), -height * .22 * Math.sin(t * 3 * Math.PI) * (1 - t), follow);
      } else {
        const t = elapsed - 80 - flight;
        if (t >= 460) return clear();
        const bounce = height * .46 * Math.sin(t / 31) * Math.exp(-t / 102) * (1 - t / 460);
        const limbBounce = -.72 * strength * Math.cos(t / 39) * Math.exp(-t / 112) * (1 - t / 460);
        paint(bounce, bounce, limbBounce);
      }
      frame = requestAnimationFrame(rebound);
    }
    frame = requestAnimationFrame(rebound);
  }

  const cancelDrag = event => event.preventDefault();
  const syncPreference = () => { if (motion.matches) clear(); };
  target.addEventListener("pointerdown", start);
  target.addEventListener("pointerup", release);
  target.addEventListener("pointercancel", release);
  target.addEventListener("lostpointercapture", release);
  target.addEventListener("dragstart", cancelDrag);
  motion.addEventListener("change", syncPreference);
  return () => {
    clearInterval(earTimer);
    cancelAnimationFrame(earFrame);
    silhouette.removeAttribute("visibility");
    earPose.removeAttribute("d");
    clear();
    target.removeEventListener("pointerdown", start);
    target.removeEventListener("pointerup", release);
    target.removeEventListener("pointercancel", release);
    target.removeEventListener("lostpointercapture", release);
    target.removeEventListener("dragstart", cancelDrag);
    motion.removeEventListener("change", syncPreference);
  };
}
