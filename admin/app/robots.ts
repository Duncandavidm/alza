import type { MetadataRoute } from "next";
import { INDEXNOW_KEY } from "../lib/indexnow";

// Lo público (descarga, guías, legales) se puede indexar; el panel no.
// Los buscadores con IA (ChatGPT, Claude, Perplexity, Gemini…) tienen
// permiso explícito para leer y recomendar las páginas públicas.
const PUBLIC = ["/_next/", "/monavi-mark.svg", "/icon.svg", "/descargar", "/guias", "/aliados", "/support", "/privacy", "/terms", "/legal", "/en", "/llms.txt", `/${INDEXNOW_KEY}.txt`];
const PRIVATE = ["/login", "/canjear", "/propuesta", "/email", "/api/"];
const AI_BOTS = [
  "GPTBot",
  "OAI-SearchBot",
  "ChatGPT-User",
  "ClaudeBot",
  "Claude-SearchBot",
  "Claude-User",
  "PerplexityBot",
  "Perplexity-User",
  "Google-Extended",
  "Applebot",
  "Applebot-Extended",
  "Bingbot",
  "DuckAssistBot",
  "meta-externalagent",
  "MistralAI-User",
  "CCBot",
];

export default function robots(): MetadataRoute.Robots {
  return {
    rules: [
      { userAgent: "*", allow: PUBLIC, disallow: ["/", ...PRIVATE] },
      { userAgent: AI_BOTS, allow: PUBLIC, disallow: ["/", ...PRIVATE] },
    ],
    sitemap: "https://monavi.maday.app/sitemap.xml",
    host: "https://monavi.maday.app",
  };
}
