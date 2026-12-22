'use strict';

(() => {
  const canvas = document.querySelector('.hero-ribbon');
  const scenery = canvas?.parentElement;
  const hero = scenery?.parentElement;
  if (!hero) return;
  const texture = new Image();
  texture.src = './member-paper.webp';
  texture.decode().then(() => { scenery.dataset.textureReady = ''; }, () => {});

  const context = canvas?.getContext('2d');
  if (!context) return;

  const reducedMotion = matchMedia('(prefers-reduced-motion: reduce)');
  const compact = matchMedia('(max-width: 46rem)');
  const segments = 40;
  const panels = 6;
  const fixedStep = 1 / 120;
  const windEnd = 1.35;
  const displacement = new Float64Array(segments + 1);
  const velocity = new Float64Array(segments + 1);
  const twist = new Float64Array(segments + 1);
  const spin = new Float64Array(segments + 1);
  const vertices = Array.from({length: panels + 1}, () =>
    Array.from({length: segments + 1}, () => ({x: 0, y: 0})));
  let pointer;
  let visible = false;
  let frame = 0;
  let previousTime;
  let accumulator = 0;
  let clock = 0;
  let width = 0;
  let height = 0;
  let ratio = 0;
  let needsMeasure = true;
  let material;

  function measure() {
    const bounds = canvas.getBoundingClientRect();
    if (!bounds.width || !bounds.height) return false;
    const nextRatio = Math.min(devicePixelRatio || 1, 1.75, 900 / bounds.width);
    needsMeasure = false;
    if (width === bounds.width && height === bounds.height && ratio === nextRatio) return true;
    width = bounds.width;
    height = bounds.height;
    ratio = nextRatio;
    const pixelWidth = Math.max(1, Math.round(width * ratio));
    const pixelHeight = Math.max(1, Math.round(height * ratio));
    if (canvas.width !== pixelWidth) canvas.width = pixelWidth;
    if (canvas.height !== pixelHeight) canvas.height = pixelHeight;

    context.setTransform(pixelWidth / width, 0, 0, pixelHeight / height, 0, 0);
    material = context.createLinearGradient(width * .18, height * .75, width, height * .1);
    material.addColorStop(0, 'rgba(156, 210, 169, 0)');
    material.addColorStop(.24, 'rgba(106, 173, 131, .28)');
    material.addColorStop(.59, 'rgba(176, 221, 184, .59)');
    material.addColorStop(1, 'rgba(230, 238, 185, .7)');
    return true;
  }

  // Each point is coupled to its neighbours. The root stays fixed and the free end carries momentum.
  function step() {
    clock += fixedStep;
    const gust = Math.max(0, Math.min(1, (windEnd - clock) / .9));
    const windStrength = gust * gust * (3 - 2 * gust) * (compact.matches ? .66 : 1);
    for (let i = 1; i <= segments; i++) {
      const t = i / segments;
      const next = Math.min(i + 1, segments);
      const distance = pointer ? Math.abs(pointer.along - t) : Infinity;
      const proximity = Math.exp(-distance * distance * 38);
      const wind = windStrength * (Math.sin(clock * 2.13 - t * 8) * .85 + Math.sin(clock * 3.7 - t * 13) * .25);
      const touch = pointer ? proximity * pointer.lift : 0;
      const lift = (wind * 3.8 + touch * 4) * t;
      const spring = displacement[i - 1] + displacement[next] - 2 * displacement[i];
      const torsion = twist[i - 1] + twist[next] - 2 * twist[i];
      velocity[i] += (lift + 145 * spring - 19 * displacement[i] - 4 * velocity[i]) * fixedStep;
      spin[i] += (wind * t * 4.2 - touch * 6 +
        125 * torsion - 21 * twist[i] - 4.9 * spin[i]) * fixedStep;
    }
    for (let i = 1; i <= segments; i++) {
      displacement[i] += velocity[i] * fixedStep;
      twist[i] += spin[i] * fixedStep;
    }
    if (pointer) {
      pointer.lift *= .96;
      if (Math.abs(pointer.lift) < .002) pointer = undefined;
    }
  }

  function project() {
    const foldDepth = compact.matches ? .18 : .24;
    for (let i = 0; i <= segments; i++) {
      const t = i / segments;
      const curve = t * Math.PI * 1.72;
      // Let the fold relax from the anchor to the tip with no velocity step at either end.
      const opening = Math.min(1, Math.max(0, (clock - .21 * t) / .64));
      const fold = 1 - opening * opening * (3 - 2 * opening);
      const openingLift = foldDepth * t * fold;
      const openingSlope = foldDepth * (fold + t * 6 * opening * (1 - opening) * .21 / .64);
      const x = width * (1.035 - .865 * t);
      const y = height * (.12 + .62 * t + .20 * Math.sin(curve) + displacement[i] + openingLift);
      const tangentX = -.865 * width;
      const tangentY = height * (.62 + .20 * Math.PI * 1.72 * Math.cos(curve) + openingSlope) +
        (displacement[Math.min(i + 1, segments)] - displacement[Math.max(0, i - 1)]) * height * segments / 2;
      const length = Math.hypot(tangentX, tangentY);
      const widthAcross = height * (.14 + .18 * Math.sin(t * Math.PI)) * (1 - .72 * t * t);
      const rotation = .22 + t * 5.8 + twist[i];
      for (let j = 0; j <= panels; j++) {
        const across = j / panels - .5;
        const offset = across * widthAcross * Math.cos(rotation);
        const depth = across * widthAcross * Math.sin(rotation);
        const perspective = 1 + depth / (height * 1.52);
        const point = vertices[j][i];
        point.x = x - tangentY / length * offset * perspective + depth * .39;
        point.y = y + tangentX / length * offset * perspective - depth * .17;
      }
    }
  }

  function trace(edge, reverse = false) {
    for (let i = 0; i <= segments; i++) {
      const point = vertices[edge][reverse ? segments - i : i];
      context.lineTo(point.x, point.y);
    }
  }

  function paint() {
    if (!material) return;
    project();
    context.clearRect(0, 0, width, height);
    context.fillStyle = material;
    for (let j = 0; j < panels; j++) {
      context.beginPath();
      const start = vertices[j][0];
      context.moveTo(start.x, start.y);
      trace(j);
      trace(j + 1, true);
      context.closePath();
      context.globalAlpha = [.70, .46, .24, .29, .45, .66][j];
      context.fill();
    }
    context.globalAlpha = .72;
    context.strokeStyle = material;
    context.lineWidth = 1;
    for (const edge of [0, 1, panels - 1, panels]) {
      context.beginPath();
      const start = vertices[edge][0];
      context.moveTo(start.x, start.y);
      trace(edge);
      context.stroke();
    }
    context.globalAlpha = 1;
  }

  function tick(time) {
    frame = 0;
    // Resize the backing store and repaint within the same frame.
    if (needsMeasure && !measure()) return;
    if (previousTime !== undefined) accumulator += Math.min((time - previousTime) / 1000, .032);
    previousTime = time;
    while (accumulator >= fixedStep) {
      step();
      accumulator -= fixedStep;
    }
    paint();
    if (!canvas.hasAttribute('data-painted')) canvas.dataset.painted = '';
    const stillMoving = clock < windEnd || pointer ||
      displacement.some(value => Math.abs(value) > .0006) || velocity.some(value => Math.abs(value) > .002) ||
      twist.some(value => Math.abs(value) > .002) || spin.some(value => Math.abs(value) > .008);
    if (stillMoving) queueFrame();
    else {
      previousTime = undefined;
      accumulator = 0;
    }
  }

  function queueFrame() {
    if (!frame && visible && !document.hidden && !reducedMotion.matches) frame = requestAnimationFrame(tick);
  }

  function refreshSize() {
    needsMeasure = true;
    queueFrame();
  }

  function updatePlayback() {
    canvas.hidden = reducedMotion.matches;
    if (visible && !document.hidden && !reducedMotion.matches) {
      refreshSize();
      return;
    }
    cancelAnimationFrame(frame);
    frame = 0;
    previousTime = undefined;
    accumulator = 0;
    pointer = undefined;
  }

  hero.addEventListener('pointermove', event => {
    if (!visible || reducedMotion.matches || compact.matches || event.pointerType !== 'mouse') return;
    const bounds = canvas.getBoundingClientRect();
    if (!bounds.width || !bounds.height) return;
    const x = (event.clientX - bounds.left) / bounds.width;
    const y = (event.clientY - bounds.top) / bounds.height;
    pointer = x < 0 || x > 1 ? undefined : {along: (1.035 - x) / .865, lift: .50 - y};
    if (pointer) queueFrame();
  });
  hero.addEventListener('pointerleave', () => { pointer = undefined; });
  document.addEventListener('visibilitychange', updatePlayback);
  reducedMotion.addEventListener('change', updatePlayback);
  if ('ResizeObserver' in window) new ResizeObserver(refreshSize).observe(canvas);
  window.addEventListener('resize', refreshSize);
  if ('IntersectionObserver' in window) {
    new IntersectionObserver(([entry]) => {
      visible = entry.isIntersecting;
      updatePlayback();
    }).observe(hero);
  } else {
    visible = true;
    updatePlayback();
  }
})();
