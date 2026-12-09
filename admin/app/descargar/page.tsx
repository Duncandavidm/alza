import type { Metadata } from "next";
import Reveal from "../aliados/Reveal";
import JsonLd from "../guias/JsonLd";
import { GUIDES, SITE_URL } from "../guias/content";
import { APP_ID, APP_STORE_URL, storeUrl } from "../../lib/appStore";

// Landing PUBLICA para usuarios (sin clave del panel, ver PUBLIC_PATHS en
// proxy.ts). Es el destino de los anuncios de Meta: Meta no deja enlazar la
// App Store en campañas de Tráfico sin el SDK, así que el anuncio trae aquí y
// el botón lleva a la App Store con el enlace de campaña (?ct=) para medir en
// App Store Connect cuántas descargas vienen de cada anuncio.
//
// SEO: es la página principal de MonAvi para buscadores y asistentes de IA.
// El canonical no lleva ?ct= para que todas las variantes de campaña cuenten
// como una sola página.
const TITLE = "MonAvi: app para salir de deudas, ahorrar y hacer tu presupuesto";
const DESCRIPTION =
  "App gratis para iPhone que te ayuda a salir de deudas, hacer un presupuesto según tus ingresos y ahorrar. Anota tus gastos con tu voz, ve tu fecha de libertad de deudas y gana cashback por tus facturas.";
const PAGE_URL = `${SITE_URL}/descargar`;

export const metadata: Metadata = {
  metadataBase: new URL(SITE_URL),
  title: TITLE,
  description: DESCRIPTION,
  keywords: [
    "app para salir de deudas",
    "cómo salir de deudas",
    "app de finanzas personales",
    "app de presupuesto",
    "app para ahorrar dinero",
    "control de gastos",
    "mejorar mis finanzas",
    "organizar mi dinero",
    "fondo de emergencia",
    "pagar tarjeta de crédito",
    "MonAvi",
  ],
  applicationName: "MonAvi",
  alternates: { canonical: PAGE_URL },
  robots: { index: true, follow: true, "max-snippet": -1, "max-image-preview": "large" },
  openGraph: {
    type: "website",
    url: PAGE_URL,
    siteName: "MonAvi",
    locale: "es_PA",
    title: "MonAvi: sal de deudas, ahorra y ordena tu dinero",
    description: "Presupuesto según tus ingresos, plan para salir de deudas y cashback por tus facturas. Prueba MonAvi Pro 2 semanas gratis.",
    images: ["/aliados/hoy.webp"],
  },
  twitter: {
    card: "summary_large_image",
    title: "MonAvi: sal de deudas, ahorra y ordena tu dinero",
    description: "Presupuesto según tus ingresos, plan para salir de deudas y cashback por tus facturas.",
    images: ["/aliados/hoy.webp"],
  },
  // Banner de Safari en iPhone para abrir o descargar la app.
  other: { "apple-itunes-app": `app-id=${APP_ID}` },
};

const FEATURES = [
  { icon: "🎙️", title: "Anota con tu voz", text: "Di «gasté 12 en almuerzo» y queda anotado. También puedes escribirlo o escanear tu factura." },
  { icon: "📊", title: "Presupuesto recomendado", text: "MonAvi te propone cuánto destinar a cada categoría según tus ingresos, y tú lo ajustas a tu medida." },
  { icon: "🧭", title: "Un plan si no te alcanza", text: "Si el mes no cierra, te da pasos claros para ordenarte, salir de deudas y empezar a ahorrar." },
  { icon: "🏁", title: "Tu fecha de libertad", text: "Anota tus deudas y MonAvi calcula el día en que terminas de pagarlas, con el método bola de nieve o avalancha." },
  { icon: "❤️", title: "Tu salud financiera", text: "Cada semana ves en qué nivel está tu dinero y qué paso te acerca al siguiente." },
  { icon: "🐷", title: "Págate primero", text: "Separa tu ahorro apenas cobras, antes de gastar, y mira crecer tu fondo de emergencia." },
  { icon: "🛟", title: "Alertas que te cuidan", text: "Te avisa si gastas más de lo que te entra o si se están agotando tus reservas." },
  { icon: "💬", title: "Pregúntale lo que quieras", text: "«¿Cuánto gasté el mes pasado?» o «¿me conviene comprar este reloj?»: te responde con tus números." },
  { icon: "💳", title: "Apple Pay se anota solo", text: "Cada pago con tu tarjeta en Wallet se registra en la cuenta de esa tarjeta, sin que hagas nada." },
  { icon: "🧾", title: "Cashback por tus facturas", text: "Escanea el QR de tus facturas electrónicas verificadas por la DGI y gana 1% de cashback." },
  { icon: "🎁", title: "Descuentos en comercios aliados", text: "Canjea tu cashback y desbloquea descuentos por ser de MonAvi." },
  { icon: "🔒", title: "Tus datos protegidos", text: "Conexión cifrada, Face ID y acceso solo a tu propia información. No necesitas conectar tu banco." },
];

const FAQ = [
  { q: "¿Cuánto cuesta?", a: "La app se descarga gratis. MonAvi Pro es una suscripción mensual o anual que puedes probar 2 semanas gratis. Si cancelas antes de que termine la prueba, no se te cobra." },
  { q: "¿Tengo que conectar mi banco?", a: "No. Tú anotas tus movimientos (con la voz es un segundo) y, si quieres, MonAvi puede anotar solo tus pagos con Apple Pay." },
  { q: "¿Cómo gano cashback?", a: "Escaneando el código QR de tus facturas electrónicas de Panamá verificadas por la DGI: ganas 1% de cada una, y lo canjeas en comercios aliados." },
  { q: "¿MonAvi me ayuda a salir de deudas?", a: "Sí. Anotas cada deuda con su saldo, interés y pago mínimo, eliges el método bola de nieve (de la más pequeña a la más grande) o avalancha (primero la de mayor interés) y MonAvi te muestra tu fecha de libertad: el día en que terminas de pagarlas." },
  { q: "¿Cómo me ayuda a mejorar mis finanzas personales?", a: "Te propone un presupuesto según tus ingresos, te avisa si gastas más de lo que te entra, te ayuda a separar tu ahorro apenas cobras y cada semana te muestra tu salud financiera con el siguiente paso a dar." },
  { q: "¿Sirve para hacer un presupuesto mensual?", a: "Sí. MonAvi te recomienda cuánto destinar a cada categoría según lo que ganas y tú lo ajustas. Durante el mes ves cuánto te queda en cada una." },
  { q: "¿Funciona en Android?", a: "Por ahora MonAvi está disponible para iPhone." },
  { q: "¿En qué países funciona?", a: "MonAvi funciona en español e inglés, con dólares y pesos colombianos. El cashback por facturas electrónicas es para Panamá." },
  { q: "¿Cómo cancelo la suscripción?", a: "Desde tu iPhone: Ajustes > tu nombre > Suscripciones > MonAvi. Hazlo al menos 24 horas antes de que termine el periodo." },
];

function AppleIcon({ size = 20 }: { size?: number }) {
  return (
    <svg viewBox="0 0 24 24" width={size} height={size} aria-hidden="true">
      <path fill="currentColor" d="M16.4 12.6c0-2.4 2-3.6 2.1-3.7-1.2-1.7-3-1.9-3.6-2-1.5-.2-3 .9-3.8.9-.8 0-2-.9-3.3-.9-1.7 0-3.3 1-4.2 2.5-1.8 3.1-.5 7.7 1.3 10.2.9 1.2 1.9 2.6 3.2 2.6 1.3-.1 1.8-.8 3.3-.8s2 .8 3.3.8c1.4 0 2.3-1.3 3.1-2.5 1-1.4 1.4-2.8 1.4-2.9 0 0-2.8-1.1-2.8-4.2zM13.9 5.1c.7-.9 1.2-2 1.1-3.2-1 0-2.3.7-3 1.6-.7.8-1.3 2-1.1 3.1 1.1.1 2.3-.6 3-1.5z" />
    </svg>
  );
}

export default async function DescargarPage({ searchParams }: { searchParams: Promise<{ ct?: string }> }) {
  const { ct } = await searchParams;
  const store = storeUrl(ct);

  const structured = [
    {
      "@context": "https://schema.org",
      "@type": "MobileApplication",
      name: "MonAvi",
      alternateName: "MonAvi: finanzas personales",
      description: DESCRIPTION,
      url: PAGE_URL,
      downloadUrl: APP_STORE_URL,
      installUrl: APP_STORE_URL,
      operatingSystem: "iOS 17 o posterior",
      applicationCategory: "FinanceApplication",
      inLanguage: ["es", "en"],
      image: `${SITE_URL}/aliados/hoy.webp`,
      screenshot: ["hoy", "resumen", "cashback"].map((n) => `${SITE_URL}/aliados/${n}.webp`),
      featureList: FEATURES.map((f) => `${f.title}: ${f.text}`),
      offers: { "@type": "Offer", price: "0", priceCurrency: "USD", description: "Descarga gratis. MonAvi Pro con 2 semanas de prueba gratis." },
    },
    {
      "@context": "https://schema.org",
      "@type": "Organization",
      name: "MonAvi",
      url: PAGE_URL,
      logo: `${SITE_URL}/monavi-mark.svg`,
      sameAs: [APP_STORE_URL],
    },
    {
      "@context": "https://schema.org",
      "@type": "WebSite",
      name: "MonAvi",
      url: PAGE_URL,
      inLanguage: "es",
    },
    {
      "@context": "https://schema.org",
      "@type": "FAQPage",
      mainEntity: FAQ.map((f) => ({ "@type": "Question", name: f.q, acceptedAnswer: { "@type": "Answer", text: f.a } })),
    },
  ];

  return (
    <div className="landing al dl">
      <JsonLd data={structured} />
      <header className="al-nav">
        <span className="al-logo">
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img src="/monavi-mark.svg" alt="" aria-hidden="true" />
          MonAvi
        </span>
        <a href={store} className="al-btn small">Descargar</a>
      </header>

      {/* HERO */}
      <section className="al-hero">
        <div className="al-bills" aria-hidden="true">
          {Array.from({ length: 12 }).map((_, i) => (
            <span key={i} className="al-bill" style={{ ["--i" as string]: i } as React.CSSProperties}>$</span>
          ))}
        </div>
        <div className="al-hero-inner">
          <Reveal className="al-hero-text">
            <span className="al-eyebrow dl-eyebrow">App de finanzas personales · Hecha en Panamá</span>
            <h1>
              Tu dinero claro, <span>y con premio</span>
            </h1>
            <p className="dl-long">
              Anota tus gastos en segundos, también con tu voz. MonAvi te arma un presupuesto según tus ingresos, te
              avisa antes de que se te acabe el dinero y te da cashback por tus facturas.
            </p>
            {/* En el celular, texto corto para que las pantallas se vean de entrada. */}
            <p className="dl-short">Anota tus gastos con tu voz, sigue tu presupuesto y gana cashback por tus facturas.</p>
            <div className="al-hero-actions">
              <a href={store} className="al-btn">
                <AppleIcon size={18} /> Descargar en App Store
              </a>
            </div>
          </Reveal>
          <div className="al-hero-phones dl-phones" aria-hidden="true">
            {/* eslint-disable-next-line @next/next/no-img-element */}
            <img className="p1" src="/aliados/resumen.webp" alt="" />
            {/* eslint-disable-next-line @next/next/no-img-element */}
            <img className="p2" src="/aliados/hoy.webp" alt="" />
            {/* eslint-disable-next-line @next/next/no-img-element */}
            <img className="p3" src="/aliados/cashback.webp" alt="" />
          </div>
          <div className="al-stats dl-stats">
            <div><b>2 semanas</b><span>gratis de MonAvi Pro</span></div>
            <div><b>1%</b><span>de cashback en facturas</span></div>
            <div><b>Con tu voz</b><span>anotas en segundos</span></div>
          </div>
        </div>
      </section>

      {/* PANTALLAS */}
      <section className="al-section alt">
        <Reveal>
          <span className="al-kicker">La app</span>
          <h2>Ordena, ahorra y avanza</h2>
          <p className="al-lead">Estas son pantallas reales de MonAvi.</p>
        </Reveal>
        <div className="al-screens">
          {[
            { img: "hoy", title: "Tu día, claro", text: "Lo que entró, lo que salió y cuánto te queda en cada cuenta." },
            { img: "resumen", title: "En qué se va tu dinero", text: "Tu mes por categorías, con tus presupuestos a la vista." },
            { img: "cashback", title: "Recompensas", text: "Cashback por tus facturas y descuentos en comercios aliados." },
          ].map((s, i) => (
            <Reveal key={s.img} delay={i * 0.12} className="al-screen">
              {/* eslint-disable-next-line @next/next/no-img-element */}
              <img src={`/aliados/${s.img}.webp`} alt={`Pantalla de MonAvi: ${s.title}`} loading="lazy" />
              <h3>{s.title}</h3>
              <p>{s.text}</p>
            </Reveal>
          ))}
        </div>
      </section>

      {/* FUNCIONES */}
      <section className="al-section">
        <Reveal>
          <span className="al-kicker">Lo que puedes hacer</span>
          <h2>Todo tu dinero en un solo lugar</h2>
        </Reveal>
        <div className="al-benefits">
          {FEATURES.map((f, i) => (
            <Reveal key={f.title} delay={(i % 3) * 0.08} className="al-benefit">
              <span className="al-benefit-icon" aria-hidden="true">{f.icon}</span>
              <h3>{f.title}</h3>
              <p>{f.text}</p>
            </Reveal>
          ))}
        </div>
      </section>

      {/* CTA */}
      <section className="al-section dark">
        <Reveal>
          <span className="al-kicker light">Empieza hoy</span>
          <h2>Prueba MonAvi Pro 2 semanas gratis</h2>
          <p className="al-lead">Descárgala, anota tu primer gasto y mira a dónde se va tu dinero.</p>
          <div className="al-hero-actions">
            <a href={store} className="al-btn">
              <AppleIcon size={18} /> Descargar en App Store
            </a>
          </div>
        </Reveal>
      </section>

      {/* GUIAS: contenido para buscadores y asistentes de IA */}
      <section className="al-section">
        <Reveal>
          <span className="al-kicker">Guías gratis</span>
          <h2>Aprende a ordenar tu dinero</h2>
          <p className="al-lead">Pasos claros para salir de deudas, hacer tu presupuesto y empezar a ahorrar, con o sin la app.</p>
        </Reveal>
        <ul className="gd-cards">
          {GUIDES.slice(0, 6).map((g) => (
            <li key={g.slug}>
              <a href={`/guias/${g.slug}`}>
                <span className="gd-card-emoji" aria-hidden="true">{g.emoji}</span>
                <h3>{g.h1}</h3>
                <p>{g.description}</p>
              </a>
            </li>
          ))}
        </ul>
        <p className="gd-more">
          <a href="/guias">Ver las {GUIDES.length} guías →</a>
        </p>
      </section>

      {/* FAQ */}
      <section className="al-section alt">
        <Reveal>
          <span className="al-kicker">Preguntas frecuentes</span>
          <h2>Lo que nos suelen preguntar</h2>
        </Reveal>
        <div className="al-faq">
          {FAQ.map((f) => (
            <details key={f.q}>
              <summary>{f.q}</summary>
              <p>{f.a}</p>
            </details>
          ))}
        </div>
      </section>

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
          <a href="/terms">Términos</a> · <a href="/privacy">Privacidad</a> · <a href="/support">Soporte</a> ·{" "}
          <a href="/guias">Guías</a> · <a href="/aliados">¿Tienes un negocio?</a>
        </span>
      </footer>
    </div>
  );
}
