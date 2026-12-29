import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import vm from "node:vm";
import ts from "typescript";

const source = readFileSync(new URL("../lib/website-events.ts", import.meta.url), "utf8");
const code = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText;
const storage = new Map();
const events = [];
const document = new EventTarget();
document.visibilityState = "hidden";
function load() {
  const exports = {};
  vm.runInNewContext(code, {
    exports, crypto, document,
    require: () => ({ useEffect: fn => fn() }),
    localStorage: { getItem: key => storage.get(key), setItem: (key, value) => storage.set(key, value) },
    fetch: async (path, options) => {
      assert.equal(path, "/api/site/v1/events");
      events.push(JSON.parse(options.body));
      return { status: 204 };
    },
  });
  return exports;
}
const page = load();
page.useWebsiteView("PRODUCT", 5);
assert.equal(events.length, 0);
document.visibilityState = "visible";
document.dispatchEvent(new Event("visibilitychange"));
page.useWebsiteView("PRODUCT", 5);
assert.equal(events.length, 1);
await new Promise(resolve => setImmediate(resolve));
const refreshed = load();
refreshed.useWebsiteView("PRODUCT", 5);
assert.equal(events.length, 1);
refreshed.useWebsiteView("ARTICLE", 5);
refreshed.useWebsiteView("PAGE", 5);
for (const actionId of [crypto.randomUUID(), crypto.randomUUID()]) {
  for (let i = 0; i < 10; i++) refreshed.trackWebsiteEvent({kind:"ACTION", id:5, actionId});
}
assert.equal(events.length, 5);
assert.equal(new Set(events.map(event => event.visitor)).size, 1);
storage.set("websiteAdminToken", "admin");
load().useWebsiteView("PRODUCT", 6);
assert.equal(events.length, 5);
console.log("Website event visibility, reload, action isolation and admin exclusion passed.");
