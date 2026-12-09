import type { MetadataRoute } from "next";
import { GUIDES, SITE_URL, UPDATED } from "./guias/content";

export default function sitemap(): MetadataRoute.Sitemap {
  const updated = new Date(UPDATED);
  return [
    { url: `${SITE_URL}/descargar`, lastModified: updated, changeFrequency: "weekly", priority: 1 },
    { url: `${SITE_URL}/guias`, lastModified: updated, changeFrequency: "weekly", priority: 0.9 },
    ...GUIDES.map((g) => ({ url: `${SITE_URL}/guias/${g.slug}`, lastModified: updated, changeFrequency: "monthly" as const, priority: 0.8 })),
    { url: `${SITE_URL}/aliados`, lastModified: updated, changeFrequency: "monthly", priority: 0.5 },
    { url: `${SITE_URL}/support`, lastModified: updated, changeFrequency: "yearly", priority: 0.3 },
    { url: `${SITE_URL}/privacy`, lastModified: updated, changeFrequency: "yearly", priority: 0.2 },
    { url: `${SITE_URL}/terms`, lastModified: updated, changeFrequency: "yearly", priority: 0.2 },
  ];
}
