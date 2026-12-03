"use client";

import { useEffect, useId, useRef, useState, type ReactNode } from "react";
import { createPortal } from "react-dom";

/** Field/section help: hover, keyboard focus or touch, without reserving form space. */
export function AdminHint({ children, text }: { children: ReactNode; text: string }) {
  const id = useId();
  const trigger = useRef<HTMLSpanElement>(null);
  const [position,setPosition] = useState<{left:number;top:number;above:boolean} | null>(null);
  const show = () => {
    const box=trigger.current?.getBoundingClientRect();if(!box)return;
    const width=Math.min(320,window.innerWidth-24);
    setPosition({left:Math.max(12,Math.min(box.left,window.innerWidth-width-12)),top:box.bottom+8,above:window.innerHeight-box.bottom<150});
  };
  useEffect(() => {
    if(!position)return;
    const close=()=>setPosition(null);
    const outside=(event:PointerEvent)=>{if(!trigger.current?.contains(event.target as Node))close()};
    const escape=(event:KeyboardEvent)=>{if(event.key==="Escape")close()};
    window.addEventListener("scroll",close,true);window.addEventListener("resize",close);document.addEventListener("pointerdown",outside);document.addEventListener("keydown",escape);
    return ()=>{window.removeEventListener("scroll",close,true);window.removeEventListener("resize",close);document.removeEventListener("pointerdown",outside);document.removeEventListener("keydown",escape)};
  },[position]);
  return <><span ref={trigger} className="admin-hint-trigger" role="button" tabIndex={0} aria-describedby={position?id:undefined} aria-expanded={Boolean(position)}
    onMouseEnter={show} onMouseLeave={()=>setPosition(null)} onFocus={show} onBlur={()=>setPosition(null)}
    onClick={event=>{event.preventDefault();event.stopPropagation();show()}}
    onKeyDown={event=>{if(event.key==="Enter"||event.key===" "){event.preventDefault();show()}}}>{children}</span>
    {position && createPortal(<span id={id} role="tooltip" className="admin-hint-tooltip" style={{left:position.left,top:position.above?(trigger.current?.getBoundingClientRect().top||0)-8:position.top,transform:position.above?"translateY(-100%)":undefined}}>{text}</span>,document.body)}</>;
}
