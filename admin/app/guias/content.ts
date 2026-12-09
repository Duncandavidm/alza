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
  {
    slug: "gastos-hormiga",
    short: "Gastos hormiga",
    emoji: "🐜",
    title: "Gastos hormiga: qué son, ejemplos y cómo controlarlos",
    h1: "Gastos hormiga: qué son y cómo dejar de perder dinero sin darte cuenta",
    description:
      "Qué son los gastos hormiga, ejemplos comunes (café, delivery, suscripciones, comisiones) y 6 pasos para detectarlos y recortarlos sin dejar de disfrutar. Calcula cuánto te cuestan al año.",
    keywords: [
      "gastos hormiga",
      "qué son los gastos hormiga",
      "ejemplos de gastos hormiga",
      "cómo eliminar gastos hormiga",
      "en qué se me va el dinero",
      "control de gastos pequeños",
    ],
    answer:
      "Los gastos hormiga son compras pequeñas y frecuentes que casi no notas (café, snacks, delivery, apps, comisiones), pero que sumadas pueden comerse el 10 % o más de tu ingreso. Para controlarlos: anota todos tus gastos durante un mes, súmalos por tipo, decide cuáles valen la pena, ponles un límite semanal y manda lo que ahorras a una meta.",
    sections: [
      {
        h2: "Qué son los gastos hormiga",
        paragraphs: [
          "Se llaman así porque, como las hormigas, cada uno es pequeño pero juntos cargan mucho. Un café de 3 dólares cada día laboral son unos 60 dólares al mes y más de 700 al año. Lo mismo pasa con el delivery, las meriendas, las apps y las comisiones del banco.",
          "El problema no es darte un gusto: es que estos gastos no se planean y no se ven. Por eso, cuando llega fin de mes, no sabes a dónde se fue el dinero.",
        ],
      },
      {
        h2: "Ejemplos de gastos hormiga",
        bullets: [
          "Café, bebidas y snacks fuera de casa.",
          "Delivery y comisiones de envío de las apps de comida.",
          "Suscripciones que no usas: streaming, apps, gimnasio.",
          "Taxis o viajes en app por trayectos cortos.",
          "Comisiones bancarias, cargos por retiro en cajeros de otros bancos y recargos por pago tardío.",
          "Compras impulsivas en línea de poco valor.",
          "Recargas de celular, lotería y apuestas pequeñas.",
        ],
      },
      {
        h2: "Cómo detectar y controlar tus gastos hormiga en 6 pasos",
        steps: [
          { name: "Anota todo durante un mes", text: "Hasta lo más pequeño. Si anotar te da pereza, hazlo con la voz justo al pagar: toma un segundo y no se te olvida." },
          { name: "Agrupa por tipo", text: "Suma cuánto gastaste en café, delivery, transporte, suscripciones y comisiones. Verlo en números cambia la conversación." },
          { name: "Multiplica por 12", text: "Calcula cuánto te cuesta cada hábito al año. Muchas veces es el equivalente a un viaje o a pagar una deuda completa." },
          { name: "Elige qué se queda", text: "No se trata de eliminar todo. Quédate con lo que de verdad disfrutas y corta lo que haces por costumbre." },
          { name: "Ponle un límite semanal", text: "Por ejemplo, 15 dólares a la semana para antojos. Cuando se acaba, se acaba hasta el lunes." },
          { name: "Manda lo que ahorras a una meta", text: "Si no le das destino, el dinero ahorrado se vuelve a gastar. Pásalo a tu fondo de emergencia o a tu deuda más cara." },
        ],
      },
      {
        h2: "Trucos que funcionan",
        bullets: [
          "Revisa tu estado de cuenta y cancela las suscripciones que no usaste el último mes.",
          "Lleva café o merienda de casa tres días a la semana en vez de cinco.",
          "Usa los cajeros de tu banco para no pagar comisiones.",
          "Espera 24 horas antes de cualquier compra en línea que no estaba planeada.",
          "Redondea cada gasto y aparta la diferencia: lo que ahorras no se siente.",
        ],
      },
    ],
    monavi: {
      title: "Cómo te ayuda MonAvi con los gastos hormiga",
      points: [
        "Anotas cada gasto en segundos con tu voz («gasté 3 en café») y los pagos con Apple Pay se anotan solos.",
        "Ves en qué categoría se va tu dinero cada mes y cuánto llevas en cada presupuesto.",
        "Le puedes preguntar «¿cuánto gasté en comida fuera este mes?» y te responde con tus números.",
        "El redondeo opcional aparta la diferencia de cada gasto hacia una meta.",
        "Retos de ahorro con racha, como el fin de semana sin gastos.",
      ],
    },
    faq: [
      { q: "¿Cuánto dinero se va en gastos hormiga?", a: "Depende de cada persona, pero es común que sumen entre el 10 % y el 20 % del ingreso. La única forma de saberlo es anotar todos los gastos durante un mes." },
      { q: "¿Las suscripciones son gastos hormiga?", a: "Sí, sobre todo las que no usas o te olvidaste que tenías. Se cobran solas cada mes y por eso pasan desapercibidas." },
      { q: "¿Tengo que eliminar todos los gastos hormiga?", a: "No. La idea es elegir cuáles valen la pena para ti y ponerles un límite, no vivir sin ningún gusto." },
    ],
  },
  {
    slug: "regla-50-30-20",
    short: "Regla 50/30/20",
    emoji: "🥧",
    title: "Regla 50/30/20: qué es y cómo aplicarla a tu sueldo (con ejemplos)",
    h1: "Regla 50/30/20: cómo repartir tu sueldo paso a paso",
    description:
      "Qué es la regla 50/30/20 del presupuesto, cómo aplicarla con ejemplos de 800, 1,500 y 3,000 dólares, qué hacer si tus gastos fijos pasan del 50 % y cómo adaptarla si tienes deudas.",
    keywords: [
      "regla 50/30/20",
      "regla 50 30 20 ejemplo",
      "cómo repartir mi sueldo",
      "método 50/30/20",
      "presupuesto 50 30 20",
      "cómo distribuir mi salario",
    ],
    answer:
      "La regla 50/30/20 reparte tu ingreso neto en tres partes: 50 % para necesidades (vivienda, comida, transporte, servicios, pagos mínimos), 30 % para gustos (salidas, compras, entretenimiento) y 20 % para ahorro y pago extra de deudas. Con un sueldo de 1,000 dólares serían 500, 300 y 200. Si tus necesidades pasan del 50 %, recorta de los gustos, no del ahorro.",
    sections: [
      {
        h2: "Qué es la regla 50/30/20",
        paragraphs: [
          "Es una forma sencilla de hacer un presupuesto sin anotar cien categorías. Tomas lo que de verdad te entra (después de impuestos y descuentos) y lo divides en tres bolsas: necesidades, gustos y ahorro.",
          "Su ventaja es que te obliga a ahorrar desde el principio y te da permiso para disfrutar sin culpa, siempre que te quedes dentro de tu 30 %.",
        ],
      },
      {
        h2: "Qué va en cada parte",
        bullets: [
          "50 % necesidades: alquiler o hipoteca, comida del supermercado, luz, agua, internet, transporte, seguro, colegio y los pagos mínimos de tus deudas.",
          "30 % gustos: comer fuera, delivery, ropa que no es indispensable, streaming, viajes, salidas y regalos.",
          "20 % ahorro y deudas: fondo de emergencia, metas, inversión y todo lo que pagues por encima del mínimo de tus deudas.",
        ],
      },
      {
        h2: "Cómo aplicar la regla 50/30/20 en 5 pasos",
        steps: [
          { name: "Calcula tu ingreso neto", text: "Usa lo que te depositan, no tu salario bruto. Si tu ingreso varía, toma el promedio de los últimos tres meses o el mes más bajo." },
          { name: "Multiplica por 0.5, 0.3 y 0.2", text: "Con 1,500 dólares: 750 para necesidades, 450 para gustos y 300 para ahorro y deudas." },
          { name: "Compara con lo que gastas hoy", text: "Anota tus gastos de un mes y ponlos en cada bolsa. Así ves si tus necesidades caben en el 50 %." },
          { name: "Págate primero el 20 %", text: "Apenas cobras, aparta el ahorro. Si esperas a fin de mes, casi nunca sobra." },
          { name: "Ajusta cada mes", text: "La regla es una guía, no una ley. Lo importante es que el ahorro no sea lo que sobra, sino lo primero." },
        ],
      },
      {
        h2: "Ejemplos con distintos sueldos",
        bullets: [
          "800 dólares: 400 necesidades, 240 gustos, 160 ahorro y deudas.",
          "1,500 dólares: 750 necesidades, 450 gustos, 300 ahorro y deudas.",
          "3,000 dólares: 1,500 necesidades, 900 gustos, 600 ahorro y deudas.",
          "3,000,000 pesos colombianos: 1,500,000 necesidades, 900,000 gustos, 600,000 ahorro y deudas.",
        ],
      },
      {
        h2: "¿Y si no me alcanza?",
        paragraphs: [
          "Si tus necesidades se comen el 60 % o el 70 %, no pasa nada: empieza con una versión 60/30/10 o 70/20/10 y ve bajando las necesidades con el tiempo (un plan de celular más barato, compartir transporte, renegociar una deuda).",
          "Si tienes deudas caras, como la tarjeta de crédito, conviene que la mayor parte del 20 % vaya a pagarlas, después de juntar un colchón pequeño para imprevistos.",
        ],
      },
    ],
    monavi: {
      title: "Cómo te ayuda MonAvi con tu presupuesto",
      points: [
        "Te recomienda cuánto destinar a cada categoría según tus ingresos, y tú lo ajustas.",
        "«Págate primero»: cuando anotas un ingreso, te propone apartar una parte a tu meta.",
        "Ves durante el mes cuánto te queda en cada presupuesto y te avisa si gastas más de lo que te entra.",
        "Funciona con dólares y con pesos colombianos.",
      ],
    },
    faq: [
      { q: "¿La regla 50/30/20 se calcula con el sueldo bruto o neto?", a: "Con el neto: lo que realmente te depositan después de impuestos, seguro social y otros descuentos." },
      { q: "¿Los pagos de deudas van en el 50 % o en el 20 %?", a: "El pago mínimo va en necesidades (50 %). Todo lo que pagas por encima del mínimo para salir antes va en el 20 %." },
      { q: "¿Sirve la regla 50/30/20 si gano poco?", a: "Sí, como punto de partida. Si tus necesidades pasan del 50 %, usa una versión 70/20/10 y ve ajustando; lo importante es ahorrar algo cada mes." },
    ],
  },
  {
    slug: "metodo-bola-de-nieve-o-avalancha",
    short: "Bola de nieve o avalancha",
    emoji: "❄️",
    title: "Método bola de nieve vs. avalancha: cuál conviene para pagar tus deudas",
    h1: "Método bola de nieve o avalancha: cuál te saca antes de deudas",
    description:
      "Diferencias entre el método bola de nieve y el método avalancha para pagar deudas, con un ejemplo en números, ventajas de cada uno y cómo elegir el que vas a terminar.",
    keywords: [
      "método bola de nieve",
      "método avalancha",
      "bola de nieve vs avalancha",
      "cómo pagar varias deudas",
      "qué deuda pagar primero",
      "snowball deudas",
    ],
    answer:
      "Los dos métodos pagan el mínimo de todas las deudas y ponen el dinero extra en una sola. La bola de nieve ataca primero la deuda más pequeña, para cerrar una pronto y ganar motivación. La avalancha ataca primero la de mayor interés, y así pagas menos intereses en total. Si tus intereses son muy distintos, la avalancha ahorra más; si te cuesta la constancia, la bola de nieve suele ser la que se termina.",
    sections: [
      {
        h2: "Cómo funciona el método bola de nieve",
        steps: [
          { name: "Ordena tus deudas de menor a mayor saldo", text: "Sin importar el interés." },
          { name: "Paga el mínimo en todas", text: "Para no caer en mora ni pagar recargos." },
          { name: "Todo el extra va a la más pequeña", text: "Hasta liquidarla." },
          { name: "Pasa ese pago a la siguiente", text: "Lo que pagabas en la primera se suma al mínimo de la segunda, y así la bola crece." },
        ],
      },
      {
        h2: "Cómo funciona el método avalancha",
        steps: [
          { name: "Ordena tus deudas de mayor a menor interés", text: "Compara la tasa anual de cada una." },
          { name: "Paga el mínimo en todas", text: "Igual que en la bola de nieve." },
          { name: "Todo el extra va a la de interés más alto", text: "Normalmente la tarjeta de crédito." },
          { name: "Pasa ese pago a la siguiente más cara", text: "Hasta terminar con todas." },
        ],
      },
      {
        h2: "Ejemplo en números",
        paragraphs: [
          "Imagina tres deudas: una tarjeta de 2,000 dólares al 36 % anual, un préstamo personal de 5,000 al 18 % y una compra a cuotas de 600 al 0 %. Puedes pagar 400 dólares al mes en total.",
          "Con la bola de nieve, primero liquidas la compra a cuotas de 600: la cierras en pocos meses y sientes el avance. Con la avalancha, primero vas por la tarjeta al 36 %: tardas más en cerrar la primera deuda, pero pagas bastante menos intereses en total y normalmente terminas antes.",
          "La diferencia crece cuanto más distintos son los intereses. Si todas tus deudas tienen un interés parecido, los dos métodos dan casi lo mismo y conviene la bola de nieve por la motivación.",
        ],
      },
      {
        h2: "Cuál elegir",
        bullets: [
          "Elige avalancha si tienes una deuda con interés mucho más alto que las demás y eres constante.",
          "Elige bola de nieve si te desanimas fácil o si tienes muchas deudas pequeñas.",
          "En cualquier caso, deja de usar la tarjeta mientras pagas y junta un colchón pequeño para imprevistos.",
          "Lo que más importa no es el método, sino no soltarlo y encadenar los pagos.",
        ],
      },
    ],
    monavi: {
      title: "Compara los dos métodos con tus deudas en MonAvi",
      points: [
        "«Tu fecha de libertad» calcula, con tus deudas reales, cuándo terminas con el método bola de nieve y con el método avalancha.",
        "Te muestra cuánto se adelanta tu fecha si pagas algo extra cada mes.",
        "Te avisa antes de la fecha de corte y de pago de tus tarjetas.",
      ],
    },
    faq: [
      { q: "¿Qué método es mejor para pagar deudas?", a: "Matemáticamente, la avalancha (mayor interés primero) porque pagas menos intereses. En la práctica, la bola de nieve funciona muy bien porque cerrar deudas pronto motiva a seguir. El mejor es el que vas a terminar." },
      { q: "¿Puedo combinar los dos métodos?", a: "Sí. Muchas personas cierran primero una o dos deudas muy pequeñas para ganar impulso y luego pasan a la de mayor interés." },
      { q: "¿Dónde veo el interés de cada deuda?", a: "En tu estado de cuenta o contrato aparece la tasa de interés, normalmente anual. Si solo ves una tasa mensual, multiplícala por 12 para compararlas." },
    ],
  },
  {
    slug: "como-dejar-de-vivir-al-dia",
    short: "Dejar de vivir al día",
    emoji: "📆",
    title: "Cómo dejar de vivir al día (de quincena en quincena): 7 pasos",
    h1: "Cómo dejar de vivir de quincena en quincena",
    description:
      "Si el dinero se te acaba antes de la próxima quincena, estos 7 pasos te ayudan a salir del ciclo: un mes de colchón, presupuesto por quincena, págate primero y menos deudas.",
    keywords: [
      "cómo dejar de vivir al día",
      "vivir de quincena en quincena",
      "no me alcanza el sueldo",
      "el dinero no me alcanza",
      "cómo llegar a fin de mes",
      "cómo organizar mi quincena",
    ],
    answer:
      "Para dejar de vivir al día: haz un presupuesto por quincena que cubra primero lo indispensable, anota cada gasto para cerrar fugas, aparta algo apenas cobras aunque sea poco, deja de usar la tarjeta para llegar a fin de mes y junta poco a poco un mes de gastos de colchón. Cuando tengas ese mes ahorrado, empiezas a pagar el mes con el dinero del mes anterior y el ciclo se rompe.",
    sections: [
      {
        h2: "Por qué el dinero no alcanza hasta la próxima quincena",
        paragraphs: [
          "Casi nunca es un solo gasto grande. Es la suma de pagos que caen todos en la misma quincena, gastos pequeños que no se anotan, intereses de la tarjeta y cero colchón para imprevistos. Cuando algo sale mal, se tapa con la tarjeta o con un préstamo, y el siguiente mes empieza más corto.",
        ],
      },
      {
        h2: "7 pasos para salir del ciclo",
        steps: [
          { name: "Haz un calendario de pagos", text: "Anota qué pagas en la primera quincena (alquiler, por ejemplo) y qué en la segunda (servicios, tarjeta). Así sabes cuánto necesitas de cada pago." },
          { name: "Presupuesto por quincena", text: "Divide tus gastos variables (comida, transporte) entre las dos quincenas para no gastarte todo en los primeros días." },
          { name: "Anota cada gasto", text: "Durante un mes, todo. Vas a encontrar fugas que puedes cerrar sin sufrir." },
          { name: "Págate primero, aunque sea poco", text: "Apenas cobras, aparta un 5 % o un 10 %. Lo que no ves, no lo gastas." },
          { name: "Deja de financiar el día a día", text: "Si usas la tarjeta para llegar al cobro, el próximo mes empiezas debiendo. Usa débito o efectivo para los gastos del día." },
          { name: "Junta un mes de gastos", text: "Es la meta que rompe el ciclo: cuando tienes un mes entero ahorrado, pagas el mes con el sueldo del mes anterior y la quincena deja de mandarte." },
          { name: "Revisa cada semana", text: "Cinco minutos los domingos para ver cuánto te queda y qué viene. Los problemas se ven antes de que lleguen." },
        ],
      },
      {
        h2: "Si de verdad no alcanza",
        bullets: [
          "Revisa los gastos fijos grandes: alquiler, carro, planes de celular e internet, seguros.",
          "Renegocia deudas caras o pide pasar la tarjeta a un plan de cuotas con menor interés.",
          "Vende lo que no usas y destina ese dinero al colchón.",
          "Busca un ingreso extra temporal y mándalo completo al fondo de emergencia o a la deuda más cara.",
        ],
      },
    ],
    monavi: {
      title: "Cómo te ayuda MonAvi a llegar a fin de mes",
      points: [
        "Te avisa si estás gastando más de lo que te entra o si se están agotando tus reservas.",
        "«Págate primero» te propone apartar una parte cada vez que anotas un ingreso.",
        "Fondo de emergencia por escalones: primero un colchón pequeño, luego 1, 3 y 6 meses de gastos.",
        "Ves cada día cuánto te queda en cada cuenta y en cada presupuesto.",
      ],
    },
    faq: [
      { q: "¿Cuánto tarda dejar de vivir al día?", a: "Depende de cuánto puedas apartar. Con un 10 % de tu ingreso, juntar un mes de gastos toma alrededor de un año; con recortes y algún ingreso extra puede ser mucho menos." },
      { q: "¿Qué hago primero, ahorrar o pagar deudas?", a: "Junta un colchón pequeño para imprevistos, luego ataca las deudas caras y después completa tu mes de gastos ahorrado." },
      { q: "¿Sirve si cobro mensual y no quincenal?", a: "Sí. Divide tu presupuesto en semanas y aparta el ahorro el mismo día que cobras." },
    ],
  },
  {
    slug: "como-controlar-mis-gastos",
    short: "Cómo controlar tus gastos",
    emoji: "🧾",
    title: "Cómo controlar tus gastos personales: método simple y app gratis",
    h1: "Cómo controlar tus gastos sin volverte loco",
    description:
      "Cómo llevar el control de tus gastos personales de forma simple: qué anotar, qué categorías usar, cuánto tiempo toma y qué app usar para anotar gastos con la voz.",
    keywords: [
      "cómo controlar mis gastos",
      "control de gastos personales",
      "app para controlar gastos",
      "cómo llevar un registro de gastos",
      "app para anotar gastos",
      "categorías de gastos personales",
    ],
    answer:
      "Para controlar tus gastos: anota cada gasto en el momento (con una app o con la voz toma segundos), usa pocas categorías (vivienda, comida, transporte, servicios, deudas, gustos, ahorro), compara cada semana lo gastado con tu presupuesto y ajusta. Lo que más importa no es la herramienta, sino anotar siempre y revisar cada semana.",
    sections: [
      {
        h2: "Por qué controlar tus gastos",
        paragraphs: [
          "No se puede mejorar lo que no se mide. Cuando anotas tus gastos durante un mes, aparecen cosas que no veías: cuánto se va en delivery, suscripciones olvidadas o comisiones. Con esa información decides tú a dónde va tu dinero, en vez de descubrirlo a fin de mes.",
        ],
      },
      {
        h2: "Cómo llevar el control en 5 pasos",
        steps: [
          { name: "Elige una sola herramienta", text: "Una app, una hoja de cálculo o una libreta. La mejor es la que vas a usar todos los días; una app con voz suele ser la más rápida." },
          { name: "Usa pocas categorías", text: "Entre 6 y 10 bastan: vivienda, comida, transporte, servicios, salud, deudas, gustos y ahorro. Demasiadas categorías cansan." },
          { name: "Anota en el momento", text: "Si lo dejas para la noche, se te olvidan los gastos pequeños. Anotar al pagar toma segundos." },
          { name: "Revisa cada semana", text: "Compara lo gastado con tu presupuesto y mira qué categoría se está pasando." },
          { name: "Ajusta y repite", text: "Al final del mes, decide qué recortas y a dónde va lo que ahorras." },
        ],
      },
      {
        h2: "Errores comunes",
        bullets: [
          "Anotar solo los gastos grandes: los pequeños son los que más sorprenden.",
          "Abandonar porque un día se te olvidó: retoma al siguiente, no hace falta perfección.",
          "Anotar y no revisar nunca: el valor está en mirar los números y decidir.",
          "Mezclar los gastos del negocio con los personales.",
        ],
      },
    ],
    monavi: {
      title: "Controla tus gastos con MonAvi",
      points: [
        "Di «gasté 12 en almuerzo» y queda anotado; también puedes escribirlo o escanear tu factura.",
        "Los pagos con Apple Pay se anotan solos en la cuenta de esa tarjeta.",
        "Presupuesto recomendado por categorías según tus ingresos.",
        "Pregúntale «¿cuánto gasté el mes pasado?» y te responde con tus números.",
        "No necesitas conectar tu banco.",
      ],
    },
    faq: [
      { q: "¿Cuál es la mejor app para controlar gastos?", a: "La que uses todos los días. MonAvi está hecha para que anotar tome segundos: con la voz, escribiendo o escaneando la factura, y los pagos con Apple Pay se anotan solos." },
      { q: "¿Cuánto tiempo tengo que anotar mis gastos?", a: "Al menos un mes completo para ver tus patrones. Lo ideal es convertirlo en hábito, porque toma segundos al día." },
      { q: "¿Es mejor una app o una hoja de Excel?", a: "Una hoja de cálculo funciona si la llenas cada día. Una app es más rápida porque la tienes en el bolsillo al momento de pagar." },
    ],
  },
  {
    slug: "como-salir-de-deudas-en-colombia",
    short: "Salir de deudas en Colombia",
    emoji: "🇨🇴",
    title: "Cómo salir de deudas en Colombia: plan, centrales de riesgo y tus derechos",
    h1: "Cómo salir de deudas en Colombia paso a paso",
    description:
      "Guía para salir de deudas en Colombia: plan de pagos en pesos, cómo negociar con el banco, qué pasa con DataCrédito y TransUnion, la ley de borrón y cuenta nueva y la insolvencia de persona natural.",
    keywords: [
      "cómo salir de deudas en Colombia",
      "salir de deudas Colombia",
      "reportado en DataCrédito qué hago",
      "ley de borrón y cuenta nueva",
      "insolvencia persona natural Colombia",
      "negociar deudas con el banco Colombia",
    ],
    answer:
      "Para salir de deudas en Colombia: haz la lista de tus deudas con saldo, tasa y cuota; deja de usar las tarjetas; paga el mínimo de todas y concentra el dinero extra en una (la de mayor tasa o la más pequeña); y si ya no puedes pagar, negocia con el banco antes de caer en mora. Si te reportaron en las centrales de riesgo, pagar y ponerte al día es lo que hace que el reporte negativo deje de mostrarse con el tiempo.",
    sections: [
      {
        h2: "Plan para pagar tus deudas en pesos",
        steps: [
          { name: "Lista todas tus deudas", text: "Tarjetas de crédito, libranzas, créditos de libre inversión, del carro, compras a cuotas en almacenes y préstamos de familiares. Para cada una: saldo, tasa efectiva anual y cuota." },
          { name: "Congela las tarjetas", text: "No uses las tarjetas mientras pagas. Diferir compras a muchas cuotas parece cómodo, pero suma intereses." },
          { name: "Arma tu presupuesto", text: "Calcula cuánto te entra y cuánto puedes destinar cada mes a deudas sin dejar de cubrir lo básico." },
          { name: "Elige el orden", text: "Paga el mínimo en todas y el extra a la de mayor tasa (avalancha) o a la de menor saldo (bola de nieve)." },
          { name: "Usa la prima y los ingresos extra", text: "Las primas de junio y diciembre y cualquier ingreso extra pueden adelantar meses tu fecha de libertad si van directo a la deuda más cara." },
        ],
      },
      {
        h2: "Cómo negociar con el banco",
        paragraphs: [
          "Si ves que no vas a poder pagar, habla con tu banco antes de atrasarte. Puedes pedir ampliar el plazo, bajar la cuota, unificar deudas en un solo crédito con menor tasa (compra de cartera) o un acuerdo de pago. Pide siempre las condiciones por escrito y compara la tasa y el costo total, no solo la cuota.",
          "Si tienes un problema con una entidad financiera, puedes acudir a su Defensor del Consumidor Financiero o presentar una queja ante la Superintendencia Financiera de Colombia.",
        ],
      },
      {
        h2: "Centrales de riesgo: DataCrédito y TransUnion",
        paragraphs: [
          "Cuando te atrasas, la entidad puede reportarte en las centrales de riesgo, como DataCrédito Experian y TransUnion. Antes de un reporte negativo deben avisarte para que puedas pagar.",
          "La ley de borrón y cuenta nueva (Ley 2157 de 2021) fijó que, cuando pagas, el dato negativo se mantiene por un tiempo limitado: el doble de lo que duró la mora, con un máximo de cuatro años. Por eso ponerte al día cuanto antes es lo que más ayuda a tu historial. Puedes consultar tu historial en las centrales de riesgo.",
        ],
      },
      {
        h2: "Si ya no puedes pagar: insolvencia de persona natural",
        paragraphs: [
          "Si estás en mora con varios acreedores y no puedes cumplir, existe el trámite de insolvencia de persona natural no comerciante, previsto en el Código General del Proceso. Se adelanta ante centros de conciliación autorizados o notarías y permite negociar un acuerdo de pago con todos los acreedores a la vez. Tiene requisitos y consecuencias, así que conviene asesorarse antes.",
        ],
      },
      {
        h2: "Cuidado con",
        bullets: [
          "Préstamos «gota a gota» o informales: cobran intereses altísimos y usan cobros abusivos.",
          "Empresas que prometen «borrarte» de las centrales de riesgo a cambio de dinero.",
          "Pedir un crédito nuevo para pagar las cuotas de otro sin bajar la tasa.",
        ],
      },
    ],
    monavi: {
      title: "Cómo te ayuda MonAvi en Colombia",
      points: [
        "Funciona en pesos colombianos.",
        "«Tu fecha de libertad» calcula cuándo terminas de pagar tus deudas, con el método bola de nieve o avalancha, y cuánto se adelanta si abonas algo extra.",
        "Te avisa antes de la fecha de corte y de pago de tus tarjetas.",
        "Presupuesto recomendado según tus ingresos y anotación de gastos con la voz.",
      ],
    },
    faq: [
      { q: "¿Cuánto tiempo dura un reporte negativo en DataCrédito?", a: "Según la ley de borrón y cuenta nueva, cuando pagas, el dato negativo se mantiene el doble del tiempo que duró la mora, con un máximo de cuatro años. Si no pagas, la situación es distinta, por eso conviene ponerse al día." },
      { q: "¿Conviene hacer compra de cartera?", a: "Conviene si la nueva tasa es claramente menor, el plazo no se alarga demasiado y dejas de usar las tarjetas que pagaste. Compara siempre el costo total." },
      { q: "¿Qué es la insolvencia de persona natural?", a: "Es un trámite para personas que no son comerciantes y no pueden pagar sus deudas. Permite negociar un acuerdo con todos los acreedores ante un centro de conciliación o una notaría. Es recomendable asesorarse antes de iniciarlo." },
    ],
  },
  {
    slug: "como-salir-de-deudas-en-panama",
    short: "Salir de deudas en Panamá",
    emoji: "🇵🇦",
    title: "Cómo salir de deudas en Panamá: plan de pagos, APC y descuento directo",
    h1: "Cómo salir de deudas en Panamá paso a paso",
    description:
      "Guía para salir de deudas en Panamá: cómo ordenar tarjetas y préstamos personales, qué es la APC, cuidado con el descuento directo, cómo negociar con el banco y dónde presentar una queja.",
    keywords: [
      "cómo salir de deudas en Panamá",
      "salir de deudas Panamá",
      "APC Panamá qué es",
      "estoy en la APC qué hago",
      "descuento directo Panamá",
      "préstamo personal Panamá deudas",
    ],
    answer:
      "Para salir de deudas en Panamá: lista tus tarjetas, préstamos personales y descuentos directos con su saldo, interés y letra; deja de usar las tarjetas; paga el mínimo de todas y concentra el dinero extra en una sola; y habla con tu banco antes de atrasarte para reestructurar. Tu comportamiento de pago queda en tu historial de la APC, así que ponerte al día cuanto antes es lo que más te ayuda.",
    sections: [
      {
        h2: "Plan para pagar tus deudas",
        steps: [
          { name: "Haz la lista completa", text: "Tarjetas de crédito, préstamos personales, préstamo de auto, compras a plazos en almacenes y descuentos directos. Para cada una: saldo, tasa de interés y letra mensual." },
          { name: "Mira cuánto te queda libre", text: "Con los descuentos directos, el salario que llega a tu cuenta puede ser mucho menor que tu salario bruto. Haz tu presupuesto con lo que realmente te depositan." },
          { name: "Deja de usar las tarjetas", text: "Mientras pagas, paga con débito o efectivo. Si sigues usando la tarjeta, la deuda no baja." },
          { name: "Concentra el pago extra", text: "Paga el mínimo en todas y lo extra a la de mayor interés (normalmente la tarjeta) o a la más pequeña." },
          { name: "Usa el décimo tercer mes", text: "Las partidas del décimo tercer mes y cualquier ingreso extra pueden adelantar tu fecha de libertad si van completas a la deuda más cara." },
        ],
      },
      {
        h2: "Qué es la APC",
        paragraphs: [
          "La APC (Asociación Panameña de Crédito) lleva el historial de crédito de las personas en Panamá. Bancos, financieras y comercios consultan tu historial antes de prestarte, y en él se ve si pagas a tiempo o si tienes atrasos.",
          "Si tienes atrasos, lo más importante es pagar o llegar a un arreglo y cumplirlo: el historial reflejará que te pusiste al día. Desconfía de quien te ofrezca «limpiarte la APC» a cambio de dinero.",
        ],
      },
      {
        h2: "Cuidado con el descuento directo",
        paragraphs: [
          "El descuento directo hace que la letra se cobre de tu salario antes de que llegue a tu cuenta. Es cómodo, pero facilita acumular préstamos y que tu salario neto se reduzca tanto que termines usando la tarjeta para vivir.",
          "Antes de aceptar un préstamo nuevo con descuento directo, revisa cuánto te quedará libre cada quincena y si el préstamo realmente baja el interés que pagas hoy.",
        ],
      },
      {
        h2: "Cómo negociar con el banco",
        bullets: [
          "Habla con el banco antes de atrasarte: puedes pedir una reestructuración, más plazo o pasar la tarjeta a un préstamo con menor interés.",
          "Compara siempre el costo total, no solo la letra: una letra más baja con un plazo mucho más largo puede salirte más cara.",
          "Pide todo por escrito.",
          "Si tienes un problema con un banco, puedes presentar una queja ante la Superintendencia de Bancos de Panamá.",
        ],
      },
    ],
    monavi: {
      title: "Cómo te ayuda MonAvi en Panamá",
      points: [
        "«Tu fecha de libertad» calcula cuándo terminas de pagar tus deudas, con el método bola de nieve o avalancha.",
        "Te avisa antes de la fecha de corte y de pago de tus tarjetas.",
        "Te recomienda un presupuesto según lo que realmente te depositan.",
        "Gana 1 % de cashback escaneando tus facturas electrónicas verificadas por la DGI y úsalo en comercios aliados.",
      ],
    },
    faq: [
      { q: "¿Cómo salgo de la APC?", a: "No se trata de «salir», sino de mejorar tu historial: paga lo atrasado o llega a un arreglo y cúmplelo. Con el tiempo, los pagos a tiempo pesan más que los atrasos antiguos." },
      { q: "¿Conviene consolidar mis deudas en un préstamo personal?", a: "Solo si el interés es claramente menor, el plazo no se alarga demasiado y dejas de usar las tarjetas que pagaste. Si las vuelves a llenar, tendrás las dos deudas." },
      { q: "¿Puedo pedir que me bajen la letra?", a: "Sí, puedes pedir una reestructuración al banco. Hazlo antes de atrasarte y compara el costo total del nuevo plan." },
    ],
  },
];

export function guideBySlug(slug: string): Guide | undefined {
  return GUIDES.find((g) => g.slug === slug);
}
