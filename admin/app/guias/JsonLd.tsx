import { headers } from "next/headers";

/// Datos estructurados (schema.org) para buscadores y buscadores con IA.
/// Lleva el nonce de la CSP (ver proxy.ts) aunque el navegador no lo ejecute.
export default async function JsonLd({ data }: { data: unknown }) {
  const nonce = (await headers()).get("x-nonce") ?? undefined;
  const json = JSON.stringify(data).replace(/</g, "\\u003c");
  return <script type="application/ld+json" nonce={nonce} dangerouslySetInnerHTML={{ __html: json }} />;
}
