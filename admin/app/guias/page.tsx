import type { Metadata } from "next";
import { GUIDES, SITE_URL } from "./content";
import JsonLd from "./JsonLd";
import AppleIcon from "./AppleIcon";
import { storeUrl } from "../../lib/appStore";

export const metadata: Metadata = {
  metadataBase: new URL(SITE_URL),
  title: "Guías de finanzas personales: salir de deudas, ahorrar y hacer un presupuesto | MonAvi",
  description:
    "Guías gratis y en español para mejorar tu vida financiera: cómo salir de deudas (también en Colombia y Panamá), hacer un presupuesto con la regla 50/30/20, controlar gastos hormiga, ahorrar dinero, armar tu fondo de emergencia y dejar de vivir al día.",
  alternates: { canonical: `${SITE_URL}/guias` },
  robots: { index: true, follow: true, "max-snippet": -1, "max-image-preview": "large" },
  openGraph: {
    type: "website",
    url: `${SITE_URL}/guias`,
    title: "Guías de finanzas personales | MonAvi",
    description: "Cómo salir de deudas, ahorrar, hacer un presupuesto y mejorar tu vida financiera.",
    siteName: "MonAvi",
    locale: "es_PA",
    images: ["/aliados/hoy.webp"],
  },
  other: { "apple-itunes-app": "app-id=6830965654" },
};

export default function GuidesPage() {
  const store = storeUrl("guias");
  const list = {
    "@context": "https://schema.org",
    "@type": "ItemList",
    name: "Guías de finanzas personales de MonAvi",
    itemListElement: GUIDES.map((g, i) => ({ "@type": "ListItem", position: i + 1, name: g.h1, url: `${SITE_URL}/guias/${g.slug}` })),
  };
  return (
    <div className="landing al gd">
      <JsonLd data={list} />
      <header className="al-nav">
        <a className="al-logo" href="/descargar">
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img src="/monavi-mark.svg" alt="" aria-hidden="true" />
          MonAvi
        </a>
        <a href={store} className="al-btn small">Descargar</a>
      </header>
      <article className="gd-article">
        <h1>Guías para mejorar tu vida financiera</h1>
        <p className="gd-lead">
          Sin palabras raras: pasos claros para salir de deudas, ordenar tu dinero y empezar a ahorrar, aunque hoy no te alcance.
        </p>
        <ul className="gd-cards">
          {GUIDES.map((g) => (
            <li key={g.slug}>
              <a href={`/guias/${g.slug}`}>
                <span className="gd-card-emoji" aria-hidden="true">{g.emoji}</span>
                <h2>{g.h1}</h2>
                <p>{g.description}</p>
              </a>
            </li>
          ))}
        </ul>
        <section className="gd-app">
          <h2>Ponlo en práctica con MonAvi</h2>
          <p>
            MonAvi anota tus gastos en segundos (también con tu voz), te arma un presupuesto según tus ingresos, calcula tu fecha
            de libertad de deudas y te ayuda a ahorrar casi sin pensarlo.
          </p>
          <a href={store} className="al-btn">
            <AppleIcon size={18} /> Descargar en App Store
          </a>
        </section>
      </article>
      <footer className="al-footer">
        <div className="al-footer-brand">
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img src="/monavi-mark.svg" alt="" aria-hidden="true" />
          <span>MonAvi · Ordena. Ahorra. Avanza.</span>
        </div>
        <span className="al-footer-links">
          <a href="/descargar">MonAvi</a> · <a href="/terms">Términos</a> · <a href="/privacy">Privacidad</a> · <a href="/support">Soporte</a>
        </span>
      </footer>
    </div>
  );
}
