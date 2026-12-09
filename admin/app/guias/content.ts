// Guías públicas de finanzas personales (/guias/...). Responden lo que la
// gente busca («cómo salir de deudas», «cómo mejorar mis finanzas»…) con
// contenido útil de verdad, y llevan a la descarga de MonAvi. También las
// leen los buscadores con IA: por eso cada guía tiene una respuesta corta al
// inicio, pasos numerados y preguntas frecuentes (ver JSON-LD en [slug]).

export type GuideSection = {
  h2: string;
  paragraphs?: string[];
  steps?: { name: string; text: string }[];
  bullets?: string[];
};

export type Guide = {
  slug: string;
  /** <title> y título para compartir. */
  title: string;
  h1: string;
  description: string;
  keywords: string[];
  /** Respuesta directa en 2–3 frases (la que citan los buscadores con IA). */
  answer: string;
  sections: GuideSection[];
  /** Cómo ayuda MonAvi con este tema (funciones reales de la app). */
  monavi: { title: string; points: string[] };
  faq: { q: string; a: string }[];
  /** Nombre corto para la lista de guías y la miga de pan. */
  short: string;
  emoji: string;
};

export const SITE_URL = "https://monavi.maday.app";
export const UPDATED = "2026-12-09";

export const GUIDES: Guide[] = [
  {
    slug: "como-salir-de-deudas",
    short: "Cómo salir de deudas",
    emoji: "⛓️",
    title: "Cómo salir de deudas: plan paso a paso (con fecha de libertad)",
    h1: "Cómo salir de deudas: un plan paso a paso que sí funciona",
    description:
      "Aprende a salir de deudas en 7 pasos: lista tus deudas, frena las nuevas, elige el método avalancha o bola de nieve y calcula tu fecha de libertad. Gratis y en español.",
    keywords: [
      "cómo salir de deudas",
      "salir de deudas rápido",
      "plan para pagar deudas",
      "método bola de nieve",
      "método avalancha deudas",
      "app para salir de deudas",
      "estoy endeudado qué hago",
    ],
    answer:
      "Para salir de deudas: anota todas tus deudas con su saldo, interés y pago mínimo; deja de sumar deuda nueva; paga el mínimo de todas y pon cada dólar extra en una sola (la de más interés con el método avalancha, o la más pequeña con el método bola de nieve). Cuando terminas una, lo que pagabas pasa a la siguiente. Con un plan así puedes calcular el mes exacto en que quedas libre.",
    sections: [
      {
        h2: "Por qué cuesta tanto salir de deudas",
        paragraphs: [
          "Las deudas no se quedan quietas: cada mes el interés se suma al saldo. Si solo pagas el mínimo de la tarjeta, la mayor parte de tu pago se va en intereses y el saldo casi no baja. Por eso mucha gente siente que paga y paga, y la deuda sigue igual.",
          "La salida no es ganar más de golpe, sino tener un orden: saber cuánto debes, a quién y a qué interés, y decidir a dónde va cada dólar extra.",
        ],
      },
      {
        h2: "Cómo salir de deudas en 7 pasos",
        steps: [
          { name: "Haz la lista completa", text: "Anota cada deuda: tarjetas, préstamos personales, del carro, a familiares. Para cada una: saldo actual, interés mensual o anual y pago mínimo. Sin la lista completa no hay plan." },
          { name: "Deja de sumar deuda nueva", text: "Mientras pagas, no uses la tarjeta para gastos del día a día. Si hace falta, guárdala y paga con débito o efectivo. Salir de deudas mientras sigues endeudándote es imposible." },
          { name: "Mira a dónde se va tu dinero", text: "Anota tus gastos por un mes. Casi siempre aparecen fugas: comidas fuera, suscripciones que no usas, compras pequeñas que suman. Ese dinero es el que vas a usar para pagar más rápido." },
          { name: "Arma un colchón pequeño", text: "Junta un fondo de emergencia inicial (por ejemplo, 500 dólares). Así, cuando llegue un imprevisto, no vuelves a la tarjeta y no pierdes lo avanzado." },
          { name: "Elige tu método: avalancha o bola de nieve", text: "Paga el mínimo en todas. Todo el dinero extra va a una sola deuda: la de interés más alto (avalancha, pagas menos intereses) o la de saldo más pequeño (bola de nieve, ves resultados antes y te motiva)." },
          { name: "Encadena los pagos", text: "Cuando terminas una deuda, no te gastes ese dinero: súmalo al pago de la siguiente. Así cada pago es más grande que el anterior y las deudas caen cada vez más rápido." },
          { name: "Calcula tu fecha de libertad y revísala cada mes", text: "Con saldos, intereses y pagos puedes saber el mes en que quedas sin deudas. Ver esa fecha acercarse, y cuánto se adelanta si pagas un poco extra, es lo que te mantiene en el plan." },
        ],
      },
      {
        h2: "Método avalancha vs. bola de nieve: ¿cuál conviene?",
        paragraphs: [
          "El método avalancha (primero la deuda de mayor interés) es el más barato: pagas menos intereses en total. El método bola de nieve (primero la más pequeña) suele motivar más, porque cierras una deuda pronto y ves avance.",
          "Si tus intereses son muy distintos (por ejemplo, una tarjeta al 3 % mensual y un préstamo al 1 %), la avalancha ahorra bastante dinero. Si te cuesta mantener la constancia, la bola de nieve puede ser la que realmente termines. Lo importante es elegir uno y no soltarlo.",
        ],
      },
      {
        h2: "Señales de que te estás sobreendeudando",
        bullets: [
          "Pagas solo el mínimo de la tarjeta casi todos los meses.",
          "Usas una tarjeta o un préstamo para pagar otra deuda.",
          "Más de un tercio de lo que ganas se va en pagos de deudas.",
          "No sabes con exactitud cuánto debes en total.",
          "Llegas a fin de mes sin dinero aunque no hayas tenido gastos raros.",
        ],
      },
      {
        h2: "Errores que alargan las deudas",
        bullets: [
          "Repartir el dinero extra entre todas las deudas en vez de concentrarlo en una.",
          "Pedir un préstamo para pagar la tarjeta y volver a llenarla.",
          "No tener ni un pequeño fondo de emergencia: el primer imprevisto te devuelve al inicio.",
          "Olvidar la fecha de corte o de pago y pagar recargos e intereses de más.",
        ],
      },
    ],
    monavi: {
      title: "Cómo te ayuda MonAvi a salir de deudas",
      points: [
        "«Tu fecha de libertad»: anota tus deudas y MonAvi calcula, mes a mes, cuándo terminas cada una y todas juntas, con el método que elijas (más interés o más pequeña primero).",
        "Te muestra cuánto se adelanta tu fecha si pagas algo extra cada mes.",
        "Te avisa antes de la fecha de corte y de pago de tu tarjeta, para que no pagues intereses ni recargos de más.",
        "«Tu salud financiera» te dice si te estás sobreendeudando y cuál es tu siguiente paso.",
        "Anotas cada gasto en segundos, también con tu voz, para encontrar el dinero que va a tus deudas.",
      ],
    },
    faq: [
      { q: "¿Qué es mejor, pagar primero la deuda más grande o la más pequeña?", a: "Pagar primero la de mayor interés (método avalancha) te ahorra más dinero. Pagar primero la más pequeña (bola de nieve) te da resultados más rápido y motiva. Ambos funcionan si pagas el mínimo en todas y concentras el dinero extra en una sola." },
      { q: "¿En cuánto tiempo puedo salir de deudas?", a: "Depende de cuánto debes, del interés y de cuánto puedes pagar cada mes. Con la lista de tus deudas se puede calcular el mes exacto; MonAvi lo hace solo con «Tu fecha de libertad» y te muestra cuánto se adelanta si pagas algo extra." },
      { q: "¿Conviene pedir un préstamo para pagar la tarjeta de crédito?", a: "Solo si el préstamo tiene un interés claramente menor y dejas de usar la tarjeta. Si la vuelves a llenar, terminas con las dos deudas." },
      { q: "¿Debo ahorrar o pagar deudas primero?", a: "Lo recomendable es juntar primero un colchón pequeño para imprevistos y luego poner todo el dinero extra en las deudas. Cuando terminas, ese mismo dinero va a tu fondo de emergencia completo." },
    ],
  },
  {
    slug: "como-mejorar-tus-finanzas-personales",
    short: "Cómo mejorar tu vida financiera",
    emoji: "🌱",
    title: "Cómo mejorar tu vida financiera: 10 hábitos que cambian tu dinero",
    h1: "Cómo mejorar tu vida financiera (aunque hoy no te alcance)",
    description:
      "10 hábitos para mejorar tus finanzas personales: saber a dónde va tu dinero, hacer un presupuesto, pagarte primero, salir de deudas y tener fondo de emergencia. Guía práctica en español.",
    keywords: [
      "cómo mejorar mi vida financiera",
      "cómo mejorar mis finanzas personales",
      "organizar mis finanzas",
      "hábitos financieros",
      "educación financiera",
      "app de finanzas personales",
      "cómo organizar mi dinero",
    ],
    answer:
      "Para mejorar tu vida financiera: anota tus gastos para saber a dónde va tu dinero, haz un presupuesto según tus ingresos, apártate un porcentaje fijo apenas cobras, arma un fondo de emergencia, paga tus deudas con un método y revisa tus números una vez por semana. No hace falta ganar más para empezar: hace falta orden y constancia.",
    sections: [
      {
        h2: "Primero, mide en qué estado está tu dinero",
        paragraphs: [
          "Antes de cambiar nada, mira cuatro cosas: si gastas más o menos de lo que te entra, cuánto pagas de deudas cada mes, si tienes ahorro para imprevistos y si ahorras algo todos los meses. Con eso sabes si estás en riesgo, por mejorar, en camino o saludable, y qué te toca primero.",
        ],
      },
      {
        h2: "10 hábitos para mejorar tus finanzas personales",
        steps: [
          { name: "Anota todos tus gastos", text: "No se puede mejorar lo que no se ve. Anotar cada gasto, aunque sea pequeño, durante un mes te muestra las fugas que no sabías que tenías." },
          { name: "Haz un presupuesto por categorías", text: "Decide cuánto va a comida, transporte, vivienda, ocio y ahorro según lo que ganas. Una buena guía es la regla 50/30/20." },
          { name: "Págate primero", text: "Apenas te entra un ingreso, aparta un porcentaje (por ejemplo, el 10 %) para tu ahorro antes de gastar. Lo que no ves, no lo gastas." },
          { name: "Arma un fondo de emergencia", text: "Empieza con un colchón pequeño y súbelo poco a poco hasta cubrir de 3 a 6 meses de gastos." },
          { name: "Sal de deudas con un plan", text: "Lista tus deudas y concentra el dinero extra en una sola (avalancha o bola de nieve) hasta terminar todas." },
          { name: "Revisa tus pagos fijos", text: "Suscripciones, planes y servicios que se cobran solos: cancela lo que no usas y anota las fechas de pago para no pagar recargos." },
          { name: "Ponle nombre a tus metas", text: "Ahorrar «para algo» funciona mejor que ahorrar «por si acaso». Viaje, carro, estudios: cada meta con su monto y su fecha." },
          { name: "Ahorra lo pequeño sin pensar", text: "Redondear cada gasto al dólar siguiente y guardar la diferencia, o hacer un reto de ahorro semanal, junta más de lo que parece." },
          { name: "Usa la tarjeta a tu favor", text: "Paga el total antes de la fecha de pago y no uses la tarjeta para gastos que no podrías pagar en efectivo." },
          { name: "Revisa tus números una vez por semana", text: "Diez minutos a la semana para ver cómo vas con tu presupuesto evitan sorpresas a fin de mes." },
        ],
      },
      {
        h2: "Qué hacer si no te alcanza el dinero",
        paragraphs: [
          "Si cada mes gastas más de lo que entra, el primer paso es cortar el déficit: anota todo, separa lo esencial (vivienda, comida, transporte, deudas) de lo que puede esperar y reduce lo segundo. Después busca ingresos extra si hace falta.",
          "No intentes cambiarlo todo a la vez. Elige un hábito, mantenlo un mes y suma el siguiente.",
        ],
      },
    ],
    monavi: {
      title: "Cómo te ayuda MonAvi a mejorar tus finanzas",
      points: [
        "«Tu salud financiera» en 4 niveles (en riesgo, por mejorar, en camino, saludable), con tu siguiente paso claro.",
        "Presupuesto recomendado según tus ingresos, que tú ajustas a tu medida.",
        "«Págate primero»: cuando anotas un ingreso, te propone apartar el 10 % a tu meta con un toque.",
        "Fondo de emergencia por escalones, redondeo opcional de gastos y retos de ahorro con racha.",
        "Alertas que te cuidan: te avisa si gastas más de lo que te entra o si se acaban tus reservas.",
        "Anotas gastos en segundos, con tu voz, escribiendo o escaneando tu factura.",
      ],
    },
    faq: [
      { q: "¿Por dónde empiezo a ordenar mis finanzas?", a: "Por anotar tus gastos durante un mes. Con eso sabes a dónde se va tu dinero y puedes armar un presupuesto realista." },
      { q: "¿Qué es la salud financiera?", a: "Es el estado general de tu dinero: si gastas menos de lo que ganas, si tus deudas están bajo control, si tienes ahorro para imprevistos y si ahorras cada mes." },
      { q: "¿Necesito ganar más para mejorar mis finanzas?", a: "No para empezar. Ordenar tus gastos, pagar deudas con un método y ahorrar un porcentaje fijo mejoran tu situación con el mismo ingreso." },
      { q: "¿Qué app me ayuda a organizar mi dinero?", a: "MonAvi es una app para iPhone que anota tus gastos (también con tu voz), te arma un presupuesto según tus ingresos, te ayuda a salir de deudas con tu fecha de libertad y te avisa antes de que se te acabe el dinero." },
    ],
  },
  {
    slug: "como-hacer-un-presupuesto",
    short: "Cómo hacer un presupuesto",
    emoji: "📊",
    title: "Cómo hacer un presupuesto personal (regla 50/30/20 y ejemplo)",
    h1: "Cómo hacer un presupuesto personal que sí puedas cumplir",
    description:
      "Paso a paso para hacer tu presupuesto mensual: calcula tus ingresos, separa gastos fijos y variables, usa la regla 50/30/20 y síguelo sin complicarte. Con ejemplo.",
    keywords: [
      "cómo hacer un presupuesto",
      "presupuesto personal",
      "presupuesto mensual",
      "regla 50 30 20",
      "cómo organizar mis gastos",
      "app de presupuesto",
    ],
    answer:
      "Para hacer un presupuesto: suma lo que te entra al mes, anota tus gastos fijos (vivienda, servicios, deudas), reparte el resto por categorías y reserva una parte para ahorro antes de gastar. Una guía simple es la regla 50/30/20: 50 % para necesidades, 30 % para gustos y 20 % para ahorro y deudas.",
    sections: [
      {
        h2: "Cómo hacer tu presupuesto en 5 pasos",
        steps: [
          { name: "Calcula tu ingreso mensual real", text: "Lo que de verdad te llega a la cuenta, después de descuentos. Si tu ingreso varía, usa el promedio de los últimos 3 meses o el mes más bajo." },
          { name: "Anota tus gastos fijos", text: "Alquiler o hipoteca, luz, agua, internet, celular, transporte, pagos de deudas y suscripciones." },
          { name: "Estima tus gastos variables", text: "Comida, salidas, compras, salud. Si no sabes cuánto gastas, anota todo durante un mes." },
          { name: "Reparte con la regla 50/30/20", text: "Ajusta hasta que tus gastos no pasen de tu ingreso: 50 % necesidades, 30 % gustos, 20 % ahorro y pago extra de deudas." },
          { name: "Síguelo durante el mes", text: "Anota cada gasto y revisa cada semana cuánto te queda en cada categoría. Ajusta el mes siguiente con lo aprendido." },
        ],
      },
      {
        h2: "Ejemplo de presupuesto con 1,000 dólares al mes",
        bullets: [
          "Necesidades (50 %): 500 dólares para vivienda, servicios, comida del súper y transporte.",
          "Gustos (30 %): 300 dólares para salidas, compras y entretenimiento.",
          "Ahorro y deudas (20 %): 200 dólares para fondo de emergencia, metas o pagar deudas más rápido.",
        ],
        paragraphs: [
          "Si tus necesidades pasan del 50 %, baja primero los gustos. Si tienes deudas caras, mueve parte de los gustos al pago de deudas hasta salir de ellas.",
        ],
      },
      {
        h2: "Por qué la mayoría de presupuestos fracasan",
        bullets: [
          "Son demasiado estrictos y no dejan nada para gustos.",
          "No se anotan los gastos pequeños, que al final del mes suman mucho.",
          "Se hacen una vez y no se revisan.",
          "No toman en cuenta gastos que no son de todos los meses (seguro, regalos, matrícula).",
        ],
      },
    ],
    monavi: {
      title: "Cómo te ayuda MonAvi con tu presupuesto",
      points: [
        "Te recomienda cuánto destinar a cada categoría según tus ingresos, y tú lo ajustas.",
        "Ves en «Hoy» cuánto llevas de cada presupuesto del mes, con barras de colores.",
        "Te avisa cuando una categoría se está pasando.",
        "Anotar es rápido: di «gasté 12 en almuerzo» y queda en su categoría.",
        "Recuerda tus pagos fijos para que no se te pasen.",
      ],
    },
    faq: [
      { q: "¿Qué es la regla 50/30/20?", a: "Es una forma de repartir tu ingreso: 50 % para necesidades, 30 % para gustos y 20 % para ahorro y pago de deudas. Es un punto de partida que ajustas a tu realidad." },
      { q: "¿Cómo hago un presupuesto si mi ingreso varía?", a: "Usa como base tu mes más bajo o el promedio de los últimos meses, y cuando ganes más, manda la diferencia a ahorro o deudas." },
      { q: "¿Cuál es la mejor app para hacer un presupuesto?", a: "La que uses todos los días. MonAvi te recomienda un presupuesto según tus ingresos y hace muy rápido anotar gastos, incluso con tu voz, que es lo que hace que un presupuesto funcione." },
    ],
  },
  {
    slug: "como-ahorrar-dinero",
    short: "Cómo ahorrar dinero",
    emoji: "🐷",
    title: "Cómo ahorrar dinero aunque ganes poco: 12 formas que funcionan",
    h1: "Cómo ahorrar dinero aunque ganes poco",
    description:
      "Formas reales de ahorrar dinero cada mes: págate primero, redondea tus gastos, reto de las 52 semanas, metas con fecha y cómo cortar gastos hormiga. Guía práctica.",
    keywords: [
      "cómo ahorrar dinero",
      "cómo ahorrar ganando poco",
      "consejos para ahorrar",
      "reto de ahorro 52 semanas",
      "gastos hormiga",
      "app para ahorrar dinero",
    ],
    answer:
      "Para ahorrar aunque ganes poco: aparta un porcentaje apenas cobras (págate primero), aunque sea el 5 %; ponle nombre y fecha a tu meta; corta los gastos hormiga; redondea tus gastos y guarda la diferencia; y usa retos de ahorro semanales. Lo que funciona es ahorrar en automático y en montos pequeños pero constantes.",
    sections: [
      {
        h2: "12 formas de ahorrar dinero cada mes",
        steps: [
          { name: "Págate primero", text: "Cuando cobras, aparta tu ahorro antes de gastar. Empieza con el 5 % o el 10 %." },
          { name: "Ponle nombre a tu meta", text: "«Fondo de emergencia: 500 dólares para marzo» motiva más que «ahorrar»." },
          { name: "Encuentra tus gastos hormiga", text: "Café, delivery, antojos, comisiones: anótalos un mes y verás cuánto suman." },
          { name: "Redondea tus gastos", text: "Si gastas 4.35, guarda 0.65 para llegar a 5. Al mes junta más de lo que crees." },
          { name: "Haz el reto de las 52 semanas", text: "Ahorra 1 dólar la semana 1, 2 la semana 2, y así. Al final del año juntas 1,378 dólares." },
          { name: "Prueba un fin de semana sin gastos", text: "Un fin de semana al mes sin compras ni salidas pagadas." },
          { name: "Revisa tus suscripciones", text: "Cancela las que no usaste el último mes." },
          { name: "Compra con lista", text: "En el súper, con lista y sin hambre, gastas menos." },
          { name: "Espera 48 horas antes de comprar", text: "Si después de dos días lo sigues queriendo, cómpralo. Muchas veces ya no." },
          { name: "Gana cashback por lo que ya compras", text: "Aprovecha programas que te devuelven un porcentaje de tus compras." },
          { name: "Ahorra cada aumento", text: "Cuando ganes más, sube tu ahorro en la misma proporción antes de subir tus gastos." },
          { name: "Mira tu avance cada semana", text: "Ver la meta acercarse es lo que hace que no la sueltes." },
        ],
      },
      {
        h2: "¿Cuánto debería ahorrar al mes?",
        paragraphs: [
          "Una referencia común es el 20 % de tus ingresos, pero si hoy no puedes, empieza con lo que puedas y súbelo poco a poco. Ahorrar 5 % todos los meses es mejor que ahorrar 20 % un mes y nada los siguientes.",
        ],
      },
    ],
    monavi: {
      title: "Cómo te ayuda MonAvi a ahorrar",
      points: [
        "«Págate primero»: al anotar un ingreso te propone apartar el 10 % a tu meta con un toque (o lo que te quepa si tienes pagos fijos y deudas).",
        "Redondeo opcional: cada gasto se redondea y la diferencia va a tu meta.",
        "Retos de ahorro con racha: 52 semanas, fin de semana sin gastos y más.",
        "Metas de ahorro con monto y fecha, y celebración cuando llegas.",
        "Cashback del 1 % por tus facturas electrónicas verificadas por la DGI en Panamá.",
      ],
    },
    faq: [
      { q: "¿Cómo empiezo a ahorrar si no me sobra nada?", a: "Empieza por anotar tus gastos para encontrar fugas, y aparta aunque sea un monto pequeño apenas cobras. La constancia importa más que el monto." },
      { q: "¿Qué es el reto de las 52 semanas?", a: "Ahorrar cada semana el número de la semana en dólares: 1 la primera, 2 la segunda, hasta 52. Al final del año juntas 1,378 dólares." },
      { q: "¿Qué son los gastos hormiga?", a: "Gastos pequeños y frecuentes (café, snacks, delivery, comisiones) que por separado parecen nada, pero al mes suman una parte grande de tu ingreso." },
    ],
  },
  {
    slug: "fondo-de-emergencia",
    short: "Fondo de emergencia",
    emoji: "🛟",
    title: "Fondo de emergencia: cuánto ahorrar y cómo armarlo paso a paso",
    h1: "Fondo de emergencia: cuánto necesitas y cómo armarlo",
    description:
      "Qué es un fondo de emergencia, cuánto dinero debe tener (de 3 a 6 meses de gastos), dónde guardarlo y cómo armarlo por escalones aunque ganes poco.",
    keywords: [
      "fondo de emergencia",
      "cuánto debe tener un fondo de emergencia",
      "cómo hacer un fondo de emergencia",
      "ahorro para imprevistos",
      "colchón financiero",
    ],
    answer:
      "Un fondo de emergencia es dinero apartado solo para imprevistos (una enfermedad, quedarte sin trabajo, una reparación). Lo recomendable es que cubra de 3 a 6 meses de tus gastos. Se arma por escalones: primero un colchón pequeño (por ejemplo, 500 dólares), luego 1 mes de gastos, después 3 y finalmente 6.",
    sections: [
      {
        h2: "Cómo armar tu fondo de emergencia por escalones",
        steps: [
          { name: "Escalón 1: colchón inicial", text: "Junta un primer monto que cubra un imprevisto chico, por ejemplo 500 dólares. Es lo que evita que vuelvas a la tarjeta." },
          { name: "Escalón 2: un mes de gastos", text: "Suma lo que gastas en un mes normal y llega a ese monto." },
          { name: "Escalón 3: tres meses", text: "Con tres meses de gastos aguantas la mayoría de imprevistos sin endeudarte." },
          { name: "Escalón 4: seis meses", text: "Ideal si tu ingreso es variable o trabajas por tu cuenta." },
        ],
      },
      {
        h2: "Dónde guardar tu fondo de emergencia",
        paragraphs: [
          "En una cuenta separada de la que usas para gastar, que puedas sacar rápido y sin penalidad. No en inversiones que puedan bajar de valor justo cuando lo necesites.",
        ],
      },
      {
        h2: "¿Fondo de emergencia o pagar deudas primero?",
        paragraphs: [
          "Primero el colchón inicial, luego deudas, luego el fondo completo. Sin colchón, el primer imprevisto te obliga a endeudarte otra vez.",
        ],
      },
    ],
    monavi: {
      title: "Cómo te ayuda MonAvi con tu fondo de emergencia",
      points: [
        "Crea solo tu meta de fondo de emergencia si no tienes colchón, y la sube de escalón en escalón: colchón inicial, 1, 3 y 6 meses de tus gastos.",
        "Celebra cada escalón que alcanzas.",
        "Te avisa si tus reservas se están agotando.",
      ],
    },
    faq: [
      { q: "¿Cuánto dinero debe tener un fondo de emergencia?", a: "Entre 3 y 6 meses de tus gastos. Si tu ingreso es variable, mejor apunta a 6." },
      { q: "¿Para qué se usa un fondo de emergencia?", a: "Solo para imprevistos reales: salud, pérdida de empleo, reparaciones urgentes. No para vacaciones ni compras planeadas." },
      { q: "¿Cómo armo un fondo de emergencia si gano poco?", a: "Por escalones y en automático: aparta un porcentaje apenas cobras y empieza por un colchón pequeño antes de pensar en los 6 meses." },
    ],
  },
  {
    slug: "como-pagar-la-tarjeta-de-credito",
    short: "Cómo pagar la tarjeta de crédito",
    emoji: "💳",
    title: "Cómo salir de la deuda de la tarjeta de crédito (fecha de corte y pago)",
    h1: "Cómo salir de la deuda de tu tarjeta de crédito",
    description:
      "Qué son la fecha de corte y la fecha de pago, por qué pagar el mínimo sale caro y cómo liquidar tu tarjeta de crédito paso a paso sin volver a llenarla.",
    keywords: [
      "cómo salir de la deuda de la tarjeta de crédito",
      "fecha de corte tarjeta de crédito",
      "pago mínimo tarjeta",
      "cómo pagar la tarjeta de crédito",
      "intereses tarjeta de crédito",
    ],
    answer:
      "Para salir de la deuda de la tarjeta: deja de usarla para gastos diarios, paga siempre más que el mínimo antes de la fecha de pago y concentra todo el dinero extra en la tarjeta de mayor interés hasta liquidarla. Pagar solo el mínimo hace que la deuda dure años, porque casi todo tu pago se va en intereses.",
    sections: [
      {
        h2: "Fecha de corte y fecha de pago: la diferencia",
        paragraphs: [
          "La fecha de corte es el día en que el banco cierra tu estado de cuenta: todo lo que compraste hasta ese día entra en ese mes. La fecha de pago (unos días después) es el límite para pagar sin recargos.",
          "Si pagas el total antes de la fecha de pago, no pagas intereses. Si pagas solo una parte, el banco cobra intereses sobre el saldo que queda.",
        ],
      },
      {
        h2: "Por qué pagar el mínimo sale tan caro",
        paragraphs: [
          "El pago mínimo está pensado para que la deuda dure. Con intereses del 2 % o 3 % mensual, la mayor parte del mínimo se va en intereses y el saldo baja muy poco. Una deuda de unos cientos de dólares puede tardar años en pagarse si solo das el mínimo.",
        ],
      },
      {
        h2: "Cómo liquidar tu tarjeta paso a paso",
        steps: [
          { name: "Congela la tarjeta", text: "Deja de usarla para gastos del día a día mientras la pagas." },
          { name: "Anota la fecha de corte y de pago", text: "Así nunca pagas tarde ni recargos." },
          { name: "Paga más que el mínimo", text: "Aunque sea un poco más cada mes, todo lo extra baja el saldo directamente." },
          { name: "Concentra el dinero extra", text: "Si tienes varias tarjetas, paga el mínimo en todas y el extra en la de mayor interés." },
          { name: "Cuando la termines, úsala solo si pagas el total", text: "La tarjeta es útil si cada mes la pagas completa antes de la fecha de pago." },
        ],
      },
    ],
    monavi: {
      title: "Cómo te ayuda MonAvi con tu tarjeta",
      points: [
        "Te avisa días antes de la fecha de corte y el día de pago de cada tarjeta.",
        "Te muestra tu crédito disponible y cuánto debes en cada tarjeta.",
        "«Tu fecha de libertad» calcula cuándo terminas de pagar si sigues así o si pagas algo extra.",
        "Los pagos con Apple Pay se anotan solos en la cuenta de esa tarjeta.",
      ],
    },
    faq: [
      { q: "¿Qué pasa si solo pago el mínimo de la tarjeta?", a: "La deuda dura mucho más y pagas muchos más intereses, porque la mayor parte del mínimo se va en intereses y el saldo casi no baja." },
      { q: "¿Cuándo conviene pagar la tarjeta, antes o después de la fecha de corte?", a: "Para no pagar intereses, paga el total del estado de cuenta antes de la fecha de pago. Pagar antes del corte además baja el saldo que reporta el banco." },
      { q: "¿Cómo dejo de depender de la tarjeta de crédito?", a: "Con un presupuesto mensual y un fondo de emergencia pequeño: así los gastos del mes y los imprevistos no terminan en la tarjeta." },
    ],
  },
];

export function guideBySlug(slug: string): Guide | undefined {
  return GUIDES.find((g) => g.slug === slug);
}
