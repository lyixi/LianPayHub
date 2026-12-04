import { readFile, writeFile } from "node:fs/promises";

const read = path => readFile(new URL(path, import.meta.url), "utf8");
const [component, css, press] = await Promise.all([
  read("../components/brand-cat.tsx"),
  read("../app/atelier.css"),
  read("../lib/brand-cat-press.mjs"),
]);

const shapes = component.match(/<svg[^>]*>([\s\S]*?)<\/svg>/)[1]
  .replace(/<defs>[\s\S]*?<\/defs>\s*/, "")
  .replace(/ style=\{\{ "--brand-cat-outline":[^\n]+? as React\.CSSProperties\}/, "")
  .replaceAll("className=", "class=")
  .replaceAll("strokeWidth=", "stroke-width=")
  .replaceAll("strokeLinecap=", "stroke-linecap=");
const motion = css.slice(css.indexOf(".brand-cat-press {"))
  .replaceAll(".brand:hover", ".brand-cat:hover")
  .replaceAll(".brand:focus-visible", ".brand-cat:focus-visible");

const svg = `<svg xmlns="http://www.w3.org/2000/svg" class="brand-cat" viewBox="-70 -70 660 660" role="img" aria-labelledby="cat-title" tabindex="0" draggable="false">
  <title id="cat-title">懒一夕白猫标识</title>
  <style><![CDATA[
    .brand-cat { display: block; width: 100vw; height: 100vh; background: #283e37; color: #fff; fill: currentColor; touch-action: none; user-select: none; }
    ${motion}
  ]]></style>
  ${shapes.trim()}
  <script><![CDATA[
    ${press.replace("export function", "function")}
    bindBrandCatPress(document.documentElement, document.documentElement);
  ]]></script>
</svg>
`;

await writeFile(new URL("../public/brand/brand-cat.svg", import.meta.url), svg);
