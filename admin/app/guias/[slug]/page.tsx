import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { GUIDES, SITE_URL, UPDATED, guideBySlug } from "../content";
import JsonLd from "../JsonLd";
import AppleIcon from "../AppleIcon";
import { APP_STORE_URL, storeUrl } from "../../../lib/appStore";

// Guía pública (sin clave del panel, ver PUBLIC_PATHS en proxy.ts).
export function generateStaticParams() {
  return GUIDES.map((g) => ({ slug: g.slug }));
}

export async function generateMetadata({ params }: { params: Promise<{ slug: string }> }): Promise<Metadata> {
  const { slug } = await params;
  const guide = guideBySlug(slug);
  if (!guide) return {};
  const url = `${SITE_URL}/guias/${guide.slug}`;
  return {
    metadataBase: new URL(SITE_URL),
    title: guide.title,
    description: guide.description,
    keywords: guide.keywords,
    alternates: { canonical: url },
    robots: { index: true, follow: true, "max-snippet": -1, "max-image-preview": "large" },
    openGraph: {
      type: "article",
      url,
      title: guide.title,
      description: guide.description,
      siteName: "MonAvi",
      locale: "es_PA",
      images: ["/aliados/hoy.webp"],
    },
    twitter: { card: "summary_large_image", title: guide.title, description: guide.description },
    other: { "apple-itunes-app": "app-id=6830965654" },
  };
}

export default async function GuidePage({ params }: { params: Promise<{ slug: string }> }) {
  const { slug } = await params;
  const guide = guideBySlug(slug);
  if (!guide) notFound();
  const url = `${SITE_URL}/guias/${guide.slug}`;
  const store = storeUrl(`guia-${guide.slug}`.slice(0, 40));
  const related = GUIDES.filter((g) => g.slug !== guide.slug);
  const allSteps = guide.sections.flatMap((s) => s.steps ?? []);

  const structured = [
    {
      "@context": "https://schema.org",
      "@type": "Article",
      headline: guide.h1,
      description: guide.description,
      inLanguage: "es",
      datePublished: UPDATED,
      dateModified: UPDATED,
      mainEntityOfPage: url,
      image: `${SITE_URL}/aliados/hoy.webp`,
      author: { "@type": "Organization", name: "MonAvi", url: `${SITE_URL}/descargar` },
      publisher: { "@type": "Organization", name: "MonAvi", logo: { "@type": "ImageObject", url: `${SITE_URL}/monavi-mark.svg` } },
      about: guide.keywords.slice(0, 3),
    },
    allSteps.length > 0 && {
      "@context": "https://schema.org",
      "@type": "HowTo",
      name: guide.h1,
      description: guide.answer,
      inLanguage: "es",
      step: allSteps.map((s, i) => ({ "@type": "HowToStep", position: i + 1, name: s.name, text: s.text })),
    },
    {
      "@context": "https://schema.org",
      "@type": "FAQPage",
      mainEntity: guide.faq.map((f) => ({ "@type": "Question", name: f.q, acceptedAnswer: { "@type": "Answer", text: f.a } })),
    },
    {
      "@context": "https://schema.org",
      "@type": "BreadcrumbList",
      itemListElement: [
        { "@type": "ListItem", position: 1, name: "MonAvi", item: `${SITE_URL}/descargar` },
        { "@type": "ListItem", position: 2, name: "Guías", item: `${SITE_URL}/guias` },
        { "@type": "ListItem", position: 3, name: guide.short, item: url },
      ],
    },
    {
      "@context": "https://schema.org",
      "@type": "MobileApplication",
      name: "MonAvi",
      operatingSystem: "iOS",
      applicationCategory: "FinanceApplication",
      url: `${SITE_URL}/descargar`,
      downloadUrl: APP_STORE_URL,
      offers: { "@type": "Offer", price: "0", priceCurrency: "USD" },
    },
  ].filter(Boolean);

  let stepNumber = 0;

  return (
    <div className="landing al gd">
      <JsonLd data={structured} />
      <header className="al-nav">
        <a className="al-logo" href="/descargar">
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img src="/monavi-mark.svg" alt="" aria-hidden="true" />
          MonAvi
        </a>
        <a href={store} className="al-btn small">Descargar</a>
      </header>

      <article className="gd-article">
        <nav className="gd-crumbs" aria-label="Miga de pan">
          <a href="/descargar">MonAvi</a> › <a href="/guias">Guías</a> › <span>{guide.short}</span>
        </nav>
        <h1>{guide.h1}</h1>
        <p className="gd-meta">Guía gratuita · Actualizada el 9 de diciembre de 2026</p>

        <div className="gd-answer">
          <strong>Respuesta corta</strong>
          <p>{guide.answer}</p>
        </div>

        <nav className="gd-toc" aria-label="Contenido">
          <strong>En esta guía</strong>
          <ol>
            {guide.sections.map((s, i) => (
              <li key={s.h2}><a href={`#s${i + 1}`}>{s.h2}</a></li>
            ))}
            <li><a href="#monavi">{guide.monavi.title}</a></li>
            <li><a href="#preguntas">Preguntas frecuentes</a></li>
          </ol>
        </nav>

        {guide.sections.map((s, i) => (
          <section key={s.h2} id={`s${i + 1}`}>
            <h2>{s.h2}</h2>
            {s.paragraphs?.map((p) => <p key={p.slice(0, 40)}>{p}</p>)}
            {s.steps && (
              <ol className="gd-steps">
                {s.steps.map((st) => {
                  stepNumber += 1;
                  return (
                    <li key={st.name}>
                      <span className="gd-step-n" aria-hidden="true">{stepNumber}</span>
                      <div>
                        <h3>{st.name}</h3>
                        <p>{st.text}</p>
                      </div>
                    </li>
                  );
                })}
              </ol>
            )}
            {s.bullets && (
              <ul className="gd-bullets">
                {s.bullets.map((b) => <li key={b}>{b}</li>)}
              </ul>
            )}
          </section>
        ))}

        <section id="monavi" className="gd-app">
          <h2>{guide.monavi.title}</h2>
          <ul>
            {guide.monavi.points.map((p) => <li key={p}>{p}</li>)}
          </ul>
          <a href={store} className="al-btn">
            <AppleIcon size={18} /> Descargar MonAvi en App Store
          </a>
          <p className="gd-small">Descarga gratis. Prueba MonAvi Pro 2 semanas gratis; si cancelas antes de que termine la prueba, no se te cobra.</p>
        </section>

        <section id="preguntas">
          <h2>Preguntas frecuentes</h2>
          <div className="al-faq">
            {guide.faq.map((f) => (
              <details key={f.q} open>
                <summary>{f.q}</summary>
                <p>{f.a}</p>
              </details>
            ))}
          </div>
        </section>

        <section>
          <h2>Más guías de finanzas personales</h2>
          <ul className="gd-related">
            {related.map((g) => (
              <li key={g.slug}>
                <a href={`/guias/${g.slug}`}><span aria-hidden="true">{g.emoji}</span> {g.short}</a>
              </li>
            ))}
          </ul>
        </section>
      </article>

      <footer className="al-footer">
        <div className="al-footer-brand">
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img src="/monavi-mark.svg" alt="" aria-hidden="true" />
          <span>MonAvi · Ordena. Ahorra. Avanza.</span>
        </div>
        <a className="al-store" href={store}>
          <AppleIcon /> MonAvi en la App Store
        </a>
        <span className="al-footer-links">
          <a href="/descargar">MonAvi</a> · <a href="/guias">Guías</a> · <a href="/terms">Términos</a> · <a href="/privacy">Privacidad</a> · <a href="/support">Soporte</a>
        </span>
      </footer>
    </div>
  );
}
