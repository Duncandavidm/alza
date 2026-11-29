import type { Metadata } from "next";
import Reveal from "../aliados/Reveal";

// Pagina PUBLICA de venta para marcas y comercios: campañas pagadas dentro
// de MonAvi (avisos dirigidos, premios por comprar un producto y estudios
// de mercado anónimos). Los precios viven en PACKAGES: se cambian aquí.
export const metadata: Metadata = {
  title: "Campañas para marcas — MonAvi",
  description:
    "Llega a personas que cuidan su dinero: avisos dirigidos, premios por comprar tu producto verificados con la factura y estudios de mercado anónimos.",
};

/// Precios de lanzamiento (US$). Cambiarlos aquí actualiza la página.
const PACKAGES = [
  {
    name: "Aviso dirigido",
    price: "$0.08",
    unit: "por persona que lo recibe",
    note: "Mínimo $40 por envío",
    highlight: false,
    features: [
      "Una notificación con tu oferta en el teléfono",
      "Eliges a quién: edad, género, qué compran y cuándo fue su última compra",
      "Solo a personas que aceptaron recibir promociones",
      "Reporte de cuántos la recibieron y la abrieron",
    ],
  },
  {
    name: "Premio por compra",
    price: "15%",
    unit: "sobre el premio entregado",
    note: "Pagas solo por compras verificadas",
    highlight: true,
    features: [
      "«Compra tu producto y gana cashback extra»",
      "Cada compra se verifica con la factura: si el producto no aparece, no se paga",
      "Tú fijas el presupuesto, las fechas y el máximo por factura",
      "Reporte semanal de ventas verificadas, unidades y monto",
    ],
  },
  {
    name: "Estudio de mercado",
    price: "$290",
    unit: "por informe",
    note: "Datos anónimos y agregados",
    highlight: false,
    features: [
      "Qué se compra, dónde, a qué hora y con qué medio de pago",
      "Ticket promedio y frecuencia por categoría o comercio",
      "Por rango de edad y género",
      "Nunca datos personales: grupos de 5 personas o más",
    ],
  },
];

const BUNDLE = {
  name: "Lanzamiento",
  price: "$690",
  text: "Un aviso dirigido a 3,000 personas + una campaña de premio por compra de 4 semanas (presupuesto del premio aparte) + el estudio de mercado de tu categoría.",
};

const STEPS = [
  { title: "Nos cuentas tu objetivo", text: "Lanzar un producto, llevar gente a tu tienda o conocer a tu cliente." },
  { title: "Armamos la campaña", text: "Elegimos juntos el público, el mensaje, el presupuesto y las fechas." },
  { title: "MonAvi la activa", text: "Las personas ven tu oferta en la app y reciben el aviso en su teléfono." },
  { title: "Ves los resultados", text: "Ventas verificadas con la factura, alcance y un informe al cierre." },
];

const FAQ = [
  { q: "¿Cómo se verifica que compraron mi producto?", a: "Las personas escanean su factura electrónica en MonAvi. Si tu producto aparece en el detalle, la compra cuenta; si no, no se paga el premio." },
  { q: "¿Ven mis datos los usuarios, o yo los suyos?", a: "Tú recibes totales, nunca nombres, correos ni facturas individuales. Los usuarios solo reciben avisos si aceptaron promociones." },
  { q: "¿Puedo pausar una campaña?", a: "Sí, en cualquier momento. El presupuesto que no se usó no se cobra." },
  { q: "¿Necesito ser comercio aliado?", a: "No. Las marcas pueden hacer campañas sin tener tienda propia; los comercios aliados además aparecen en la sección de descuentos." },
];

const WHATSAPP_URL =
  "https://wa.me/50767389720?text=" + encodeURIComponent("Hola, quiero hacer una campaña de mi marca en MonAvi.");

export default function CampanasPage() {
  return (
    <div className="landing al">
      <header className="al-nav">
        <span className="al-logo">
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img src="/monavi-mark.svg" alt="" aria-hidden="true" />
          MonAvi <em>Campañas</em>
        </span>
        <a href={WHATSAPP_URL} className="al-btn small">Quiero una campaña</a>
      </header>

      <section className="al-hero">
        <div className="al-hero-inner">
          <Reveal className="al-hero-text">
            <span className="al-eyebrow">Para marcas y comercios · Panamá</span>
            <h1>
              Llega a quien <span>ya está comprando</span>
            </h1>
            <p>
              Avisos dirigidos, premios por comprar tu producto verificados con la factura y estudios de mercado anónimos, dentro de la app que
              las personas usan para cuidar su dinero.
            </p>
            <div className="al-hero-actions">
              <a href="#precios" className="al-btn">Ver precios</a>
              <a href={WHATSAPP_URL} className="al-btn ghost">Hablar por WhatsApp</a>
            </div>
          </Reveal>
        </div>
      </section>

      <section className="al-section" id="precios">
        <Reveal>
          <span className="al-kicker">Precios de lanzamiento</span>
          <h2>Paga por resultados, no por promesas</h2>
          <p className="al-lead">Sin contratos largos. Pausa cuando quieras.</p>
        </Reveal>
        <div className="al-plans">
          {PACKAGES.map((plan, index) => (
            <Reveal key={plan.name} delay={index * 0.08} className={plan.highlight ? "al-plan featured" : "al-plan"}>
              {plan.highlight && <span className="al-plan-badge">Más pedido</span>}
              <h3>{plan.name}</h3>
              <p className="al-plan-price">
                {plan.price} <small>{plan.unit}</small>
              </p>
              <p className="al-plan-note">{plan.note}</p>
              <ul className="al-checks">
                {plan.features.map((feature) => (
                  <li key={feature}>{feature}</li>
                ))}
              </ul>
              <a href={WHATSAPP_URL} className={plan.highlight ? "al-btn" : "al-btn ghost"}>Lo quiero</a>
            </Reveal>
          ))}
        </div>
        <Reveal className="al-bundle">
          <div>
            <span className="al-kicker">Paquete</span>
            <h3>
              {BUNDLE.name} · {BUNDLE.price}
            </h3>
            <p>{BUNDLE.text}</p>
          </div>
          <a href={WHATSAPP_URL} className="al-btn">Pedir el paquete</a>
        </Reveal>
      </section>

      <section className="al-section alt">
        <Reveal>
          <span className="al-kicker">Cómo funciona</span>
          <h2>Tu campaña en 4 pasos</h2>
        </Reveal>
        <ol className="al-steps">
          {STEPS.map((step, index) => (
            <Reveal key={step.title} delay={index * 0.1} className="al-step">
              <span className="al-step-n">{index + 1}</span>
              <h3>{step.title}</h3>
              <p>{step.text}</p>
            </Reveal>
          ))}
        </ol>
      </section>

      <section className="al-section">
        <Reveal>
          <span className="al-kicker">Preguntas</span>
          <h2>Lo que nos preguntan las marcas</h2>
        </Reveal>
        <div className="al-faq">
          {FAQ.map((item) => (
            <details key={item.q}>
              <summary>{item.q}</summary>
              <p>{item.a}</p>
            </details>
          ))}
        </div>
        <p className="al-lead" style={{ marginTop: 24 }}>
          Escríbenos a <a href="mailto:hola@maday.app">hola@maday.app</a> o por <a href={WHATSAPP_URL}>WhatsApp</a>. Precios en dólares, más ITBMS.
        </p>
      </section>
    </div>
  );
}
