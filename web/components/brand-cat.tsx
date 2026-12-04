import { useEffect, useId, useRef } from "react";
import { bindBrandCatPress } from "@/lib/brand-cat-press.mjs";

export function BrandCat() {
  const svg = useRef<SVGSVGElement>(null);
  const outlineId = useId();

  useEffect(() => {
    const cat = svg.current;
    const link = cat?.closest("a");
    if (cat && link) return bindBrandCatPress(cat, link);
  }, []);

  return (
    <svg ref={svg} className="brand-cat" viewBox="0 0 520 520" aria-hidden="true" focusable="false">
      <defs>
        <filter id={outlineId} filterUnits="userSpaceOnUse" x="0" y="0" width="520" height="520">
          <feMorphology in="SourceAlpha" operator="dilate" radius="7.5" result="outer" />
          <feComposite in="outer" in2="SourceAlpha" operator="out" result="rim" />
          <feFlood floodColor="currentColor" result="ink" />
          <feComposite in="ink" in2="rim" operator="in" />
        </filter>
      </defs>
      <g className="brand-cat-line">
        <path d="M14 259 Q260 259 503 259" fill="none" stroke="currentColor" strokeWidth="13" strokeLinecap="round" className="brand-cat-thread" />
      </g>
      <path className="brand-cat-pressed-thread" fill="none" stroke="currentColor" strokeWidth="13" strokeLinecap="round" />
      <g className="brand-cat-drop">
        <g className="brand-cat-press" style={{ "--brand-cat-outline": `url(#${outlineId})` } as React.CSSProperties}>
          <path className="brand-cat-body" d="M134 259 C122 256 116 226 103 199 Q115 196 131 214 Q145 204 162 205 Q170 184 181 170 Q192 178 190 213 C191 219 202 211 216 206 C245 189 280 185 319 192 C357 197 390 216 401 249 C405 261 406 274 405 286 L388 285 C389 275 385 268 382 264 C376 254 367 257 359 270 C350 280 336 278 317 259 C270 259 210 259 184 259 C163 259 150 259 134 259Z" />
          <path className="brand-cat-ear-pose" />
          <path className="brand-cat-paw" d="M317 259 Q342 246 359 270 C350 284 352 288 356 296 C357 305 345 323 338 336 C334 344 324 343 326 333 C327 322 334 307 339 300 C325 289 331 259 317 259Z" />
          <g className="brand-cat-tail-joint">
            <path className="brand-cat-tail" d="M387.9 277.6 Q387.7 282.5 387.6 285.0 Q387.5 287.5 387.3 289.9 Q387.2 292.4 387.0 294.8 Q386.9 297.2 386.7 299.6 Q386.5 302.0 386.3 304.4 Q386.0 306.8 385.7 309.1 Q385.5 311.5 385.1 313.8 Q384.7 316.1 384.3 318.4 Q383.8 320.7 383.3 323.0 Q382.8 325.2 382.1 327.5 Q381.5 329.7 380.7 331.9 Q380.0 334.0 379.1 336.2 Q378.3 338.3 377.3 340.3 Q376.3 342.4 375.2 344.4 Q374.1 346.3 372.9 348.2 Q371.6 350.1 370.3 351.9 Q368.9 353.7 367.4 355.3 Q365.9 357.0 364.3 358.5 Q362.6 360.1 360.8 361.5 Q359.1 362.8 357.2 364.0 Q355.3 365.2 353.3 366.2 Q351.3 367.3 349.2 368.1 Q347.1 368.9 344.9 369.4 L342.7 370.0 A4.3 4.3 0 0 0 343.8 378.5 Q349.3 377.8 352.0 377.1 Q354.7 376.4 357.3 375.5 Q359.9 374.5 362.3 373.3 Q364.8 372.1 367.2 370.6 Q369.5 369.2 371.7 367.5 Q373.9 365.8 376.0 364.0 Q378.0 362.1 379.9 360.1 Q381.8 358.1 383.5 355.9 Q385.2 353.8 386.7 351.5 Q388.3 349.3 389.6 346.9 Q391.0 344.5 392.2 342.1 Q393.5 339.7 394.5 337.2 Q395.6 334.7 396.5 332.2 Q397.4 329.6 398.2 327.1 Q399.0 324.5 399.7 321.9 Q400.4 319.4 400.9 316.8 Q401.5 314.2 401.9 311.6 Q402.4 309.0 402.8 306.4 Q403.2 303.9 403.5 301.3 Q403.8 298.7 404.0 296.1 Q404.3 293.6 404.5 291.0 Q404.7 288.5 404.8 286.0 Q405.0 283.4 405.1 280.9 L405.3 278.4 Z" />
          </g>
        </g>
      </g>
    </svg>
  );
}
