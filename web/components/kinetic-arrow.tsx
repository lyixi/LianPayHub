"use client";

import { useEffect, useRef } from "react";

type Direction = "left" | "right" | "up-right" | "down";

const rotation: Record<Direction, number> = { right: 0, left: 180, "up-right": -45, down: 90 };
const shaftLength = 14;
const shaftShape = `M-${shaftLength} -1H-2L1 0l-3 1H-${shaftLength}Z`;

const acceleration = "cubic-bezier(.333333, 0, .666667, .333333)";
const deceleration = "cubic-bezier(.333333, .666667, .666667, 1)";
const edgeEasing = "cubic-bezier(.333333, .45, .666667, .783333)";

function arrowFlight(origin: DOMMatrix, bounds: DOMRect) {
  const edge = (x: number, y: number) => Math.min(
    Math.abs(x) < .001 ? Infinity : ((x > 0 ? bounds.right : bounds.left) - origin.e) / x,
    Math.abs(y) < .001 ? Infinity : ((y > 0 ? bounds.bottom : bounds.top) - origin.f) / y,
  );
  const scale = Math.hypot(origin.a, origin.b);
  const front = edge(origin.a, origin.b);
  const rear = edge(-origin.a, -origin.b) - shaftLength;
  const blend = Math.min(6 / scale, front * .75, rear * .75);
  if (!Number.isFinite(blend) || blend <= 0) return;

  const retreat = 2.2;
  const drawEnd = 120;
  const edgeDuration = 90;
  const exitStart = front - blend;
  const arrivalStart = -rear + blend;

  // Match the two adjacent strokes to the start and end slopes of edgeEasing.
  const edgeSpeed = 2 * blend / edgeDuration;
  const exit = drawEnd + 2 * (exitStart + retreat) / (1.35 * edgeSpeed);
  const vanish = exit + edgeDuration;
  const reappear = vanish + 35;
  const arrival = reappear + edgeDuration;
  const land = arrival - 2 * arrivalStart / (.65 * edgeSpeed);
  const rebound = land + 38;
  const rest = rebound + 67;
  const duration = rest + 75;
  const offset = (time: number) => time / duration;

  const travel = (time: number, x: number, opacity = 1, easing?: string): Keyframe => ({
    offset: offset(time), transform: `translateX(${x}px)`, opacity, easing,
  });
  const wings = (time: number, width: number, easing = "ease-in-out"): Keyframe => ({
    offset: offset(time), transform: `scaleY(${width})`, easing,
  });

  return {
    duration,
    shaft: [
      travel(0, 0, 1, "ease-out"),
      travel(drawEnd, -retreat, 1, acceleration),
      travel(exit, exitStart, 1, edgeEasing),
      travel(vanish, front + blend, 0),
      travel(reappear, -rear - blend, 0, edgeEasing),
      travel(arrival, arrivalStart, 1, deceleration),
      travel(land, 0, 1, "ease-in-out"),
      travel(rebound, -.8, 1, "ease-in-out"),
      travel(rest, 0),
      travel(duration, 0),
    ],
    head: [
      wings(0, 1, "ease-out"),
      wings(drawEnd, .87),
      wings(exit + 20, 1.27),
      wings(vanish, .87),
      wings(reappear + 44, 1.10),
      wings(land, 1.035),
      wings(rebound, .95),
      wings(rest, 1),
      wings(duration, 1),
    ],
    outline: [
      { offset: 0, strokeOpacity: 0 },
      { offset: offset(drawEnd), strokeOpacity: 0 },
      { offset: offset(exit), strokeOpacity: .9 },
      { offset: offset(arrival), strokeOpacity: .9 },
      { offset: offset(land), strokeOpacity: 0 },
      { offset: 1, strokeOpacity: 0 },
    ],
    feathers: [
      { offset: 0, transform: "scaleY(0)", opacity: 0, easing: "ease-out" },
      { offset: offset(drawEnd), transform: "scaleY(1)", opacity: 1 },
      { offset: offset(rest), transform: "scaleY(1)", opacity: 1, easing: "ease-out" },
      { offset: 1, transform: "scaleY(0)", opacity: 0 },
    ],
  };
}

export function KineticArrow({ direction = "right", size = 18 }: { direction?: Direction; size?: number }) {
  const glyph = useRef<SVGGElement>(null);

  useEffect(() => {
    const arrow = glyph.current;
    const icon = arrow?.ownerSVGElement;
    const control = arrow?.closest<HTMLElement>("a, button");
    if (!arrow || !icon || !control) return;

    const shaft = arrow.querySelector<SVGGElement>("[data-arrow-shaft]");
    const point = arrow.querySelector<SVGPathElement>("[data-arrow-point]");
    const feathers = arrow.querySelector<SVGPathElement>("[data-arrow-feathers]");
    const head = arrow.querySelector<SVGPathElement>("[data-arrow-head]");
    if (!shaft || !point || !feathers || !head) return;

    const reducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)");
    let animations: Animation[] = [];

    const play = () => {
      if (reducedMotion.matches || animations.some(animation => animation.playState === "running")) return;
      const origin = arrow.getScreenCTM();
      if (!origin) return;

      // Text links and cards use the icon's bounds so the stroke doesn't cross their labels.
      const bounds = (control.textContent?.trim() ? icon : control).getBoundingClientRect();
      const flight = arrowFlight(origin, bounds);
      if (!flight) return;
      animations = [
        shaft.animate(flight.shaft, flight.duration),
        head.animate(flight.head, flight.duration),
        point.animate(flight.outline, flight.duration),
        feathers.animate(flight.feathers, flight.duration),
      ];
    };
    const onPointerEnter = (event: PointerEvent) => {
      if (event.pointerType === "mouse") play();
    };
    const onFocus = () => {
      if (control.matches(":focus-visible")) play();
    };
    const cancel = () => animations.forEach(animation => animation.cancel());
    const onMotionChange = () => { if (reducedMotion.matches) cancel(); };

    control.addEventListener("pointerenter", onPointerEnter);
    control.addEventListener("focusin", onFocus);
    reducedMotion.addEventListener("change", onMotionChange);
    return () => {
      cancel();
      control.removeEventListener("pointerenter", onPointerEnter);
      control.removeEventListener("focusin", onFocus);
      reducedMotion.removeEventListener("change", onMotionChange);
    };
  }, []);

  return (
    <svg className="kinetic-arrow" width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" focusable="false">
      <g transform={`rotate(${rotation[direction]} 12 12)`}>
        <g ref={glyph} transform="translate(19 12)">
          <g data-arrow-shaft="">
            <path data-arrow-feathers="" d="M-9.6 0l-2.8-2.2M-9.6 0l-2.8 2.2" strokeWidth="1.4" vectorEffect="non-scaling-stroke" opacity="0" />
            <path data-arrow-point="" d={shaftShape} fill="currentColor" stroke="var(--kinetic-flight-outline, transparent)" strokeWidth="1.2" strokeLinejoin="miter" vectorEffect="non-scaling-stroke" strokeOpacity="0" />
          </g>
          <path data-arrow-head="" d="M-7 -7L0 0l-7 7" vectorEffect="non-scaling-stroke" />
        </g>
      </g>
    </svg>
  );
}
