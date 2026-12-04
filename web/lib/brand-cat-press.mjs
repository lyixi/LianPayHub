export function bindBrandCatPress(cat, target) {
  const body = cat.querySelector(".brand-cat-press");
  const silhouette = cat.querySelector(".brand-cat-body");
  const earPose = cat.querySelector(".brand-cat-ear-pose");
  const thread = cat.querySelector(".brand-cat-pressed-thread");
  const paw = cat.querySelector(".brand-cat-paw");
  const tail = cat.querySelector(".brand-cat-tail-joint");
  const tailShape = cat.querySelector(".brand-cat-tail");
  const motion = matchMedia("(prefers-reduced-motion: reduce)");
  let pointer = null;
  let frame = 0;
  let depth = 0;
  let threadDepth = 0;
  let flex = 0;
  let idleTail;
  let earFrame = 0;
  let lookTimer;
  let earTimer;
  let tailRelax;
  let lastLanding = -Infinity;

  cat.setAttribute("data-cat-ready", "");

  function clearEars() {
    cancelAnimationFrame(earFrame);
    earFrame = 0;
    silhouette.removeAttribute("visibility");
    earPose.removeAttribute("d");
  }

  function twitchEars(ear = "both") {
    if (motion.matches || document.hidden || cat.hasAttribute("data-press")) return false;
    clearEars();
    const start = performance.now();
    const beat = ear === "both" ? 110 : 145;
    const amplitudes = ear === "both" ? [1, .8, .56] : [.82];

    function twitch(now) {
      const elapsed = Math.max(0, now - start);
      const index = Math.floor(elapsed / beat);
      if (index >= amplitudes.length || motion.matches || document.hidden) return clearEars();
      const t = (elapsed % beat) / beat;
      const bend = Math.sin(2 * Math.PI * t) * Math.sin(Math.PI * t) ** 2 * amplitudes[index];
      // Each frame starts from the current hover pose. Keep both ear roots fixed.
      const path = getComputedStyle(silhouette).d.match(/^path\("(.*)"\)$/)?.[1]
        ?? silhouette.getAttribute("d");
      let coordinate = 0;
      const offsets = {
        ...(ear !== "right" && { 6: 13, 7: 5, 8: 9, 9: 3 }),
        ...(ear !== "left" && { 16: 6, 17: 2, 18: 15, 19: 6, 20: 10, 21: 3 }),
      };
      earPose.setAttribute("d", path.replace(/-?\d+(?:\.\d+)?/g, value =>
        String(Number(value) + (offsets[coordinate++] ?? 0) * bend)));
      silhouette.setAttribute("visibility", "hidden");
      earFrame = requestAnimationFrame(twitch);
    }

    earFrame = requestAnimationFrame(twitch);
    return true;
  }

  function tailIsQuiet() {
    const animation = tailShape.getAnimations().find(item => item.animationName === "brand-cat-flick");
    const phase = animation?.effect?.getComputedTiming().progress;
    return phase == null || (phase > .09 && phase < .69);
  }

  function idleEars() {
    if (motion.matches || document.hidden) {
      earTimer = setTimeout(idleEars, 7000);
    } else if (earFrame || !tailIsQuiet() || cat.hasAttribute("data-press") ||
        performance.now() - lastLanding < 450 || tailRelax?.playState === "running") {
      earTimer = setTimeout(idleEars, 180);
    } else {
      twitchEars();
      earTimer = setTimeout(idleEars, 7000);
    }
  }

  function notice(event) {
    if (event.pointerType !== "mouse" && event.pointerType !== "pen") return;
    if (motion.matches) return;
    const screen = silhouette.getScreenCTM();
    const point = screen && new DOMPoint(event.clientX, event.clientY).matrixTransform(screen.inverse());
    const ear = point && point.x < 150 ? "left" : "right";
    const twitched = twitchEars(ear);
    clearTimeout(lookTimer);
    lookTimer = setTimeout(() => cat.setAttribute("data-look", ""), twitched ? 75 : 0);
  }

  function relax() {
    clearTimeout(lookTimer);
    const wasLooking = cat.hasAttribute("data-look");
    cat.removeAttribute("data-look");
    if (!wasLooking || motion.matches || cat.hasAttribute("data-press") || !tailIsQuiet()) return;
    tailRelax?.cancel();
    tailRelax = tailShape.animate([
      { transform: "rotate(0deg)" },
      { transform: "rotate(5deg)", offset: .64 },
      { transform: "rotate(-1.5deg)", offset: .84 },
      { transform: "rotate(0deg)" },
    ], { duration: 530, easing: "ease-in-out" });
  }

  earTimer = setTimeout(idleEars, 7000);

  function paint(catY, threadY = catY, limbFlex = 0, pawCurl = 0, tailFollow = 0) {
    depth = catY;
    threadDepth = threadY;
    flex = limbFlex;
    body.setAttribute("transform", `translate(0 ${catY})`);
    const floor = 259 + threadY;
    thread.setAttribute("d", `M14 259 Q104 259 171 ${259 + threadY * .88}
      Q190 ${floor} 209 ${floor} H316
      Q335 ${floor} 350 ${259 + threadY * .88} Q440 259 503 259`);
    paw.setAttribute("transform", `rotate(${-limbFlex * 11 + pawCurl} 350 270)`);
    tail.setAttribute("transform", `rotate(${limbFlex * 13 + tailFollow} 397 278)`);
  }

  function clear() {
    cancelAnimationFrame(frame);
    lastLanding = performance.now();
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
    clearEars();
    tailRelax?.cancel();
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
      const y = initial + (102 - initial) * progress;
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
    const height = 16 + Math.max(0, pressed) * 1.2;
    const flight = 270 + Math.max(0, pressed) * 1.8;
    idleTail ??= tailShape.getAnimations()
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
        const pawCurl = t < 170 ? -16 * strength * Math.sin(Math.PI * t / 170) ** 2 : 0;
        const tailFollow = 9 * strength * Math.sin(t / 47) * Math.exp(-t / 185) * (1 - t / 460);
        paint(bounce, bounce, limbBounce, pawCurl, tailFollow);
      }
      frame = requestAnimationFrame(rebound);
    }
    frame = requestAnimationFrame(rebound);
  }

  const cancelDrag = event => event.preventDefault();
  const syncPreference = () => {
    if (motion.matches) {
      relax();
      clearEars();
      tailRelax?.cancel();
      clear();
    } else if (target.matches(":hover")) {
      cat.setAttribute("data-look", "");
    }
  };
  target.addEventListener("pointerenter", notice);
  target.addEventListener("pointerleave", relax);
  target.addEventListener("pointerdown", start);
  target.addEventListener("pointerup", release);
  target.addEventListener("pointercancel", release);
  target.addEventListener("lostpointercapture", release);
  target.addEventListener("dragstart", cancelDrag);
  motion.addEventListener("change", syncPreference);
  return () => {
    clearTimeout(earTimer);
    clearTimeout(lookTimer);
    clearEars();
    tailRelax?.cancel();
    cat.removeAttribute("data-cat-ready");
    cat.removeAttribute("data-look");
    clear();
    target.removeEventListener("pointerdown", start);
    target.removeEventListener("pointerenter", notice);
    target.removeEventListener("pointerleave", relax);
    target.removeEventListener("pointerup", release);
    target.removeEventListener("pointercancel", release);
    target.removeEventListener("lostpointercapture", release);
    target.removeEventListener("dragstart", cancelDrag);
    motion.removeEventListener("change", syncPreference);
  };
}
