// Node 22+ with --experimental-strip-types
import assert from "node:assert/strict";
import { accentHue, dominantHue, logoHue } from "../lib/logo-hue.ts";

const sample = (...groups) => dominantHue(Uint8ClampedArray.from(
  groups.flatMap(([count, ...rgba]) => Array(count).fill(rgba).flat())
));
const blue = [30, 92, 220, 255];
const warm = [255, 20, 0, 255];
const ink = sample([100, ...blue]);

assert.equal(sample([50, 0, 0, 0, 0], [20, 250, 250, 250, 255], [25, 0, 0, 0, 255]), undefined);
assert.equal(sample([1000, 100, 100, 100, 255], [4, ...warm]), undefined);
assert.equal(sample([100, ...blue], [100, ...warm]), undefined);
assert.equal(sample([1000, 255, 0, 0, 25], [60, ...blue]), ink);
assert.equal(sample([600, 255, 255, 255, 255], [100, ...blue], [5, ...warm]), ink);
assert.ok(ink > 240 && ink < 280);
assert.ok(Math.abs(accentHue("#1e5cdc") - ink) <= 2.5);
assert.equal(accentHue("#888888"), undefined);
assert.equal(accentHue("invalid"), undefined);
assert.equal(accentHue(null), undefined);
// Similar magenta hues straddle 0° in OKLab. They should reinforce each
// other even if a third, unrelated color covers more than either one alone.
const seam = sample([80, 235, 40, 140, 255], [80, 232, 42, 120, 255], [90, ...blue]);
assert.ok(seam >= 345 || seam <= 15);
assert.equal(sample([400, 0, 0, 0, 0]), undefined);
assert.equal(sample([80, ...blue], [80, ...warm], [80, 0, 255, 0, 255]), undefined);
assert.equal(sample([64, 0, 255, 0, 255], [400, 255, 0, 0, 85]), 140);
assert.equal(sample([90, 255, 0, 0, 100], [90, ...blue]), ink);
// Deterministic frame changes independent of a browser's animation clock.
const frameData = [warm, blue].map(rgba => Uint8ClampedArray.from(Array(100).fill(rgba).flat()));
globalThis.document = {createElement: () => ({getContext: () => ({
  drawImage() {}, clearRect() {}, getImageData: () => ({data: frameData.shift()})
})})};
const animated = {src: "https://example.invalid/logo.gif", naturalWidth: 10, naturalHeight: 10, isConnected: true};
assert.equal(await logoHue(animated), undefined);
assert.equal(frameData.length, 0);
assert.equal(await logoHue(animated), undefined);
delete globalThis.document;
console.log("Logo hue checks passed");
