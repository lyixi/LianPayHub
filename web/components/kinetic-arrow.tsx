"use client";

import { motion, useReducedMotion } from "framer-motion";
import { useEffect, useRef, useState } from "react";

type Direction = "left" | "right" | "up-right" | "down";
type Phase = "rest" | "anticipate" | "punch" | "settle";

const rotation: Record<Direction, number> = { right: 0, left: 180, "up-right": -45, down: 90 };
const springs: Record<Phase, { type: "spring"; stiffness: number; damping: number; mass: number }> = {
  rest: { type: "spring", stiffness: 360, damping: 26, mass: .55 },
  anticipate: { type: "spring", stiffness: 260, damping: 20, mass: .6 },
  punch: { type: "spring", stiffness: 650, damping: 18, mass: .48 },
  settle: { type: "spring", stiffness: 300, damping: 18, mass: .62 },
};

export function KineticArrow({ direction = "right", size = 18 }: { direction?: Direction; size?: number }) {
  const svg = useRef<SVGSVGElement>(null);
  const timers = useRef<ReturnType<typeof setTimeout>[]>([]);
  const active = useRef(false);
  const [phase, setPhase] = useState<Phase>("rest");
  const reducedMotion = useReducedMotion();

  useEffect(() => {
    const parent = svg.current?.closest("a, button");
    if (!parent) return;
    if (reducedMotion) { active.current = false; setPhase("rest"); }
    const clearTimers = () => { timers.current.forEach(clearTimeout); timers.current = []; };
    const enter = () => {
      if (reducedMotion || active.current) return;
      active.current = true;
      clearTimers();
      setPhase("anticipate");
      timers.current = [
        setTimeout(() => setPhase("punch"), 135),
        setTimeout(() => setPhase("settle"), 405),
      ];
    };
    const leave = () => {
      if (parent.matches(":hover, :focus-visible")) return;
      active.current = false;
      clearTimers();
      setPhase("rest");
    };
    parent.addEventListener("pointerenter", enter);
    parent.addEventListener("pointerleave", leave);
    parent.addEventListener("focusin", enter);
    parent.addEventListener("focusout", leave);
    if (parent.matches(":hover, :focus-visible")) enter();
    return () => {
      clearTimers();
      parent.removeEventListener("pointerenter", enter);
      parent.removeEventListener("pointerleave", leave);
      parent.removeEventListener("focusin", enter);
      parent.removeEventListener("focusout", leave);
    };
  }, [reducedMotion]);

  const tip = direction === "down"
    ? { rest: 19, anticipate: 16.8, punch: 27, settle: 20.5 }[phase]
    : { rest: 19, anticipate: 18, punch: 23, settle: 20.8 }[phase];
  const tailInset = { rest: 5, anticipate: 3.8, punch: 7.5, settle: 6.7 }[phase];
  const center = { x1: Math.min(tailInset, tip - 14), x2: tip };
  const transition = reducedMotion ? { duration: 0 } : springs[phase];

  return <svg ref={svg} className="kinetic-arrow" width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" focusable="false">
    <g transform={`rotate(${rotation[direction]} 12 12)`}>
      <motion.line x1={5} y1={12} x2={19} y2={12} animate={center} transition={transition} vectorEffect="non-scaling-stroke" />
      <motion.line x1={12} y1={5} x2={19} y2={12} animate={{ x2: tip }} transition={transition} vectorEffect="non-scaling-stroke" />
      <motion.line x1={12} y1={19} x2={19} y2={12} animate={{ x2: tip }} transition={transition} vectorEffect="non-scaling-stroke" />
    </g>
  </svg>;
}
