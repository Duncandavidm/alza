// Avisa a IndexNow (Bing y otros buscadores; Bing alimenta la búsqueda de
// ChatGPT y Copilot) de todas las páginas del sitemap público.
//
//   node admin/scripts/indexnow.mjs          avisa ya
//   node admin/scripts/indexnow.mjs --wait   espera a que el despliegue nuevo
//                                            esté en vivo (lo usa el workflow)
import { readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const SITE = "https://monavi.maday.app";
const KEY = readFileSync(join(root, "lib/indexnow.ts"), "utf8").match(/INDEXNOW_KEY = "([a-f0-9]{32})"/)[1];
const SLUGS = [...readFileSync(join(root, "app/guias/content.ts"), "utf8").matchAll(/^\s+slug: "([a-z0-9-]+)",$/gm)].map((m) => m[1]);
const wait = process.argv.includes("--wait");
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function text(url) {
  const res = await fetch(url, { cache: "no-store", redirect: "manual" });
  return res.ok ? res.text() : "";
}

async function liveUrls() {
  const key = (await text(`${SITE}/${KEY}.txt`)).trim();
  const sitemap = await text(`${SITE}/sitemap.xml`);
  const urls = [...sitemap.matchAll(/<loc>([^<]+)<\/loc>/g)].map((m) => m[1]);
  const ready = key === KEY && SLUGS.every((s) => urls.includes(`${SITE}/guias/${s}`));
  return { ready, urls };
}

if (wait) await sleep(180_000); // Vercel tarda un par de minutos en publicar.
let state = await liveUrls();
for (let i = 0; wait && !state.ready && i < 40; i++) {
  await sleep(20_000);
  state = await liveUrls();
}
if (!state.ready) {
  console.error("El sitio todavía no tiene la clave o las guías nuevas; no se avisa.");
  process.exit(1);
}

const body = { host: new URL(SITE).host, key: KEY, keyLocation: `${SITE}/${KEY}.txt`, urlList: state.urls };
const res = await fetch("https://api.indexnow.org/indexnow", {
  method: "POST",
  headers: { "Content-Type": "application/json; charset=utf-8" },
  body: JSON.stringify(body),
});
console.log(`IndexNow ${res.status}: ${state.urls.length} URLs`);
if (res.status !== 200 && res.status !== 202) {
  console.error(await res.text());
  process.exit(1);
}
