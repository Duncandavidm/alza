// Enlace a MonAvi en la App Store con el código de campaña (?ct=) para medir
// en App Store Connect cuántas descargas vienen de cada página o anuncio.
export const APP_ID = "6830965654";
const PROVIDER_TOKEN = "129442037";
export const APP_STORE_URL = `https://apps.apple.com/app/id${APP_ID}`;

/// Campaña: solo letras, números y guiones, hasta 40.
export function storeUrl(campaign: string | undefined): string {
  const ct = (campaign ?? "web").toLowerCase().replace(/[^a-z0-9-]/g, "").slice(0, 40) || "web";
  return `https://apps.apple.com/app/apple-store/id${APP_ID}?pt=${PROVIDER_TOKEN}&ct=${ct}&mt=8`;
}
