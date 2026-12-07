import type { Metadata } from "next";
import Reveal from "../aliados/Reveal";

// Landing PUBLICA para usuarios (sin clave del panel, ver PUBLIC_PATHS en
// proxy.ts). Es el destino de los anuncios de Meta: Meta no deja enlazar la
// App Store en campañas de Tráfico sin el SDK, así que el anuncio trae aquí y
// el botón lleva a la App Store con el enlace de campaña (?ct=) para medir en
// App Store Connect cuántas descargas vienen de cada anuncio.
export const metadata: Metadata = {
  title: "MonAvi — Tu dinero claro y con premio",
  description:
    "Anota tus gastos en segundos, también con tu voz. Presupuesto recomendado según tus ingresos, alertas que te cuidan y cashback por tus facturas. Prueba MonAvi Pro 2 semanas gratis.",
  openGraph: {
    title: "MonAvi — Tu dinero claro y con premio",
    description: "Ordena tu dinero, ahorra y gana cashback por tus facturas. Prueba MonAvi Pro 2 semanas gratis.",
    images: ["/aliados/hoy.webp"],
  },
};

const APP_ID = "6830965654";
const PROVIDER_TOKEN = "129442037";

/// Enlace a la App Store con la campaña (solo letras, números y guiones).
function storeUrl(campaign: string | undefined): string {
  const ct = (campaign ?? "web").toLowerCase().replace(/[^a-z0-9-]/g, "").slice(0, 40) || "web";
  return `https://apps.apple.com/app/apple-store/id${APP_ID}?pt=${PROVIDER_TOKEN}&ct=${ct}&mt=8`;
}

const FEATURES = [
  { icon: "🎙️", title: "Anota con tu voz", text: "Di «gasté 12 en almuerzo» y queda anotado. También puedes escribirlo o escanear tu factura." },
  { icon: "📊", title: "Presupuesto recomendado", text: "MonAvi te propone cuánto destinar a cada categoría según tus ingresos, y tú lo ajustas a tu medida." },
  { icon: "🧭", title: "Un plan si no te alcanza", text: "Si el mes no cierra, te da pasos claros para ordenarte, salir de deudas y empezar a ahorrar." },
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
  { q: "¿Funciona en Android?", a: "Por ahora MonAvi está disponible para iPhone." },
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

  return (
    <div className="landing al dl">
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
            <span className="al-eyebrow dl-eyebrow">Finanzas personales · Hecha en Panamá</span>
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
          <a href="/aliados">¿Tienes un negocio?</a>
        </span>
      </footer>
    </div>
  );
}
