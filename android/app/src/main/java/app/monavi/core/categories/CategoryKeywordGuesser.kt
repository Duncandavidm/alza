package app.monavi.core.categories

import app.monavi.core.alphanumericWords
import app.monavi.core.foldedLowercase
import app.monavi.core.swiftCount
import app.monavi.data.model.TransactionCategory

// Port de MonAvi/Core/CategoryKeywordGuesser.swift

/**
 * Sugiere una categoria a partir de lo que el usuario escribe en "¿Qué fue?"
 * (ej. "hamburguesa" → Comida, "quincena" → Ingreso). Puro y sin red.
 *
 * 1. Frases de varias palabras primero; gana la mas larga.
 * 2. Si ninguna frase coincide, palabra por palabra: la palabra clave mas
 *    larga que empiece la palabra; entre categorias distintas gana la de
 *    mayor prioridad ([priority]).
 *
 * Las palabras clave de 3 letras o menos y las que empiezan con "=" tienen
 * que ser la palabra entera.
 */
object CategoryKeywordGuesser {
    /** Palabras de ingreso: solo se usan cuando el movimiento es una entrada. */
    val incomeKeywords: List<String> = listOf(
        "salario", "sueldo", "quincena", "pago", "pagaron", "me pagaron", "pago de nomina",
        "nomina", "planilla", "honorarios", "comision", "bono", "bonificacion",
        "venta", "ventas", "vendi", "cobro", "cobre", "cliente", "freelance", "factura cobrada",
        "aguinaldo", "decimo", "decimo tercer mes", "tercer mes", "xiii mes", "propina", "propinas",
        "intereses", "interes ganado", "reembolso", "devolucion", "reintegro", "dividendos",
        "pension", "jubilacion", "remesa", "me depositaron", "me transfirieron", "me yapearon",
        "ingreso", "ganancia", "utilidades", "alquiler cobrado", "arriendo cobrado",
    )

    /** Palabras clave por categoria (la prioridad la da [priority]). */
    val keywordsByCategory: List<Pair<TransactionCategory, List<String>>> = listOf(
        TransactionCategory.HOUSING to listOf(
            "arriendo", "arrendamiento", "alquiler", "alquiler casa", "alquiler apartamento",
            "=renta", "rentas", "renta de casa", "renta del apartamento", "hipoteca", "hipotecario",
            "mensualidad casa", "mensualidad de la casa", "mensualidad apartamento",
            "mensualidad del apartamento", "mensualidad apto", "mensualidad del apto",
            "apartamento", "=apto", "condominio", "cuota de mantenimiento", "cuota mantenimiento",
            "mantenimiento", "administracion", "administracion del edificio", "=ph",
            "propiedad horizontal", "mueble", "muebles", "colchon", "reparacion casa",
            "reparacion de la casa", "arreglo casa", "plomero", "plomeria", "electricista",
            "cerrajero", "pintura casa", "pintor", "aire acondicionado", "fumigacion",
            "empleada domestica", "empleada", "limpieza casa", "jardinero", "deposito de alquiler",
            "vivienda", "casa nueva",
        ),
        TransactionCategory.UTILITIES to listOf(
            "luz", "factura de luz", "recibo de luz", "electricidad", "ensa", "naturgy", "edemet",
            "edechi", "agua", "recibo de agua", "idaan", "internet", "wifi", "cable onda",
            "cableonda", "=cable", "tigo", "mas movil", "masmovil", "=movil", "=claro", "digicel",
            "liberty", "celular", "telefono", "recarga", "recargas", "=plan",
            "plan de datos", "plan celular", "plan del celular", "=gas", "tanque de gas",
            "cilindro", "cilindro de gas", "gas de cocina", "basura", "aseo", "servicios",
            "servicios publicos",
        ),
        TransactionCategory.GROCERIES to listOf(
            "supermercado", "super", "=sup", "mercado", "minisuper", "mini super", "abarrotes",
            "abarroteria", "=rey", "el rey", "riba smith", "ribasmith", "super 99", "super99",
            "=xtra", "super xtra", "machetazo", "el machetazo", "el fuerte", "pricesmart",
            "price smart", "felipe motta", "despensa", "viveres", "super carnes", "supercarnes",
            "romero", "super romero", "carniceria", "frutas", "verduras", "legumbres",
            "aguacate", "compra del super", "compras del super", "mercado de abastos",
            "aceite de oliva", "arroz", "huevos", "leche", "pan de molde", "jumbo",
        ),
        TransactionCategory.FOOD to listOf(
            "almuerzo", "almorzar", "desayuno", "desayunar", "cena", "cenar", "comida",
            "comida rapida", "hamburguesa", "burger", "burger king", "pizza", "pollo", "sushi",
            "tacos", "taco", "burrito", "empanada", "hojaldra", "carimanola", "patacones",
            "sandwich", "emparedado", "cafe", "cafeteria", "restaurante", "restaurant", "fonda",
            "kfc", "mcdonald", "mcdonalds", "mc donalds", "subway", "domino", "dominos",
            "papa john", "papa johns", "pio pio", "piopio", "nikos", "niko s", "starbucks",
            "dunkin", "delivery", "pedidosya", "pedidos ya", "uber eats", "ubereats", "appetito",
            "appetito24", "helado", "helados", "panaderia", "postre", "dulces", "merienda",
            "lonchera", "arroz con pollo", "perro caliente", "perros calientes", "hot dog", "pasteleria", "pastel",
            "batido", "jugo", "snack", "comer afuera", "antojo",
        ),
        TransactionCategory.TRANSPORT to listOf(
            "gasolina", "gasolinera", "combustible", "diesel", "taxi", "uber", "indrive", "cabify",
            "didi", "=bus", "buses", "pasaje de bus", "pasaje del bus", "metrobus", "metro",
            "tarjeta metro", "tarjeta del metro", "recarga metro", "recarga del metro",
            "recarga metrobus", "peaje", "panapass", "corredor", "corredor norte", "corredor sur",
            "estacionamiento", "parking", "parquimetro", "taller", "mecanico", "llanta", "llantas",
            "aceite", "cambio de aceite", "lavado", "lavado de carro", "lavado del carro",
            "car wash", "repuestos", "repuesto", "revisado", "carro", "=auto", "seguro del carro",
            "seguro de auto", "mantenimiento del carro", "placa", "grua", "bateria del carro",
            "transporte", "moto",
        ),
        TransactionCategory.HEALTH to listOf(
            "farmacia", "farmacias", "arrocha", "metro plus", "metroplus", "medicina", "medicinas",
            "medicamento", "medicamentos", "pastillas", "doctor", "doctora", "medico", "medica",
            "cita medica", "consulta", "consulta medica", "clinica", "hospital", "laboratorio",
            "examenes", "examen de sangre", "dentista", "odontologo", "ortodoncia", "optica",
            "lentes", "seguro medico", "seguro de salud", "poliza de salud", "terapia",
            "fisioterapia", "psicologo", "psicologa", "psiquiatra", "pediatra", "ginecologo",
            "vitaminas", "gimnasio", "=gym", "smart fit", "salud", "inyeccion", "vacuna",
        ),
        TransactionCategory.CLOTHING to listOf(
            "ropa", "ropa interior", "zapatos", "zapatillas", "tenis", "sandalias", "camisa",
            "camiseta", "pantalon", "jeans", "vestido", "blusa", "falda", "medias", "zara",
            "h m", "=hm", "stevens", "uniforme", "uniformes", "bershka", "pull and bear",
            "forever 21", "nike", "adidas", "carters", "traje", "corbata", "cartera", "bolso",
        ),
        TransactionCategory.SHOPPING to listOf(
            "amazon", "temu", "shein", "aliexpress", "ebay", "do it center", "doit center",
            "novey", "cochez", "ferreteria", "panafoto", "electronicos", "electronica",
            "celular nuevo", "telefono nuevo", "iphone nuevo", "multimax", "tienda", "compras",
            "conway", "titan", "audiofoto", "best buy", "mall", "albrook", "multiplaza",
            "apple store", "laptop", "computadora", "audifonos", "televisor",
        ),
        TransactionCategory.SUBSCRIPTIONS to listOf(
            "netflix", "spotify", "disney", "disney plus", "hbo", "hbo max", "=max", "prime video",
            "amazon prime", "youtube premium", "youtube music", "=apple", "apple music",
            "apple tv", "apple one", "icloud", "chatgpt", "openai", "claude", "membresia",
            "suscripcion", "suscripciones", "crunchyroll", "paramount", "google one",
            "game pass", "xbox game pass", "playstation plus", "ps plus", "nintendo online",
            "canva", "dropbox", "office 365", "microsoft 365", "duolingo", "deezer", "star plus",
        ),
        TransactionCategory.ENTERTAINMENT to listOf(
            "cine", "cinepolis", "cinemark", "pelicula", "concierto", "juego", "juegos",
            "videojuego", "playstation", "=ps5", "xbox", "nintendo", "steam", "teatro", "boletos",
            "entradas", "evento", "boliche", "bolos", "museo", "parque de diversiones",
            "entretenimiento", "partido", "estadio",
        ),
        TransactionCategory.GOING_OUT to listOf(
            "salir", "salida", "salidas", "cena fuera", "cena afuera", "tragos", "trago",
            "cerveza", "cervezas", "birras", "=bar", "bares", "discoteca", "=disco", "fiesta",
            "rumba", "parranda", "karaoke", "copa de vino", "copas", "vino", "licor", "=seco",
            "happy hour", "jangueo",
        ),
        TransactionCategory.EDUCATION to listOf(
            "colegio", "escuela", "universidad", "=u", "matricula", "mensualidad colegio",
            "mensualidad del colegio", "mensualidad escolar", "mensualidad de la universidad",
            "libros", "libro", "utiles", "utiles escolares", "curso", "cursos", "clases", "clase",
            "udemy", "platzi", "coursera", "tutor", "tutoria", "diplomado", "maestria",
            "seminario", "inscripcion", "educacion", "guarderia", "kinder",
        ),
        TransactionCategory.PETS to listOf(
            "veterinario", "veterinaria", "vet", "perro", "perros", "perrito", "perrita", "gato",
            "gatos", "gatito", "mascota", "mascotas", "concentrado", "croquetas", "grooming",
            "=pet", "pets", "petshop", "pet shop", "petco", "comida de perro", "comida para perro",
            "comida del perro", "comida de gato", "comida para gato", "comida del gato",
            "arena para gato", "arena de gato", "bano del perro", "vacuna del perro",
        ),
        TransactionCategory.GIFTS to listOf(
            "regalo", "regalos", "cumpleanos", "obsequio", "detalle", "donacion", "donativo",
            "ofrenda", "diezmo", "baby shower", "dia de la madre", "dia del padre", "san valentin",
            "aniversario",
        ),
        TransactionCategory.TRAVEL to listOf(
            "hotel", "hostal", "airbnb", "vuelo", "vuelos", "pasaje", "pasaje aereo",
            "boleto avion", "boleto de avion", "boleto aereo", "=copa", "copa airlines",
            "maleta", "equipaje", "viaje", "vacaciones", "hospedaje", "booking", "expedia",
            "aeropuerto", "tocumen", "alquiler de carro", "renta de carro", "rent a car",
            "crucero", "tour",
        ),
        TransactionCategory.SAVINGS to listOf(
            "ahorro", "ahorros", "ahorre", "guarde", "alcancia", "deposito a plazo",
            "plazo fijo", "fondo de emergencia", "cuenta de ahorro", "meta de ahorro",
        ),
        TransactionCategory.SUPPLIERS to listOf(
            "proveedor", "proveedores", "pago a proveedor", "pago al proveedor", "mercancia",
            "mercaderia", "insumos", "materia prima", "distribuidor", "distribuidora",
            "inventario",
        ),
        TransactionCategory.TRANSFERS to listOf(
            "transferencia", "transferencias", "transferi", "transferir", "=ach", "yappy",
            "yapee", "nequi", "envie dinero", "envie plata", "le pase", "le pase plata",
            "mande plata", "mande dinero", "le mande", "envio de dinero", "western union",
            "remesa enviada",
        ),
    )

    /** Ante un empate entre palabras sueltas de categorias distintas, gana la primera de esta lista. */
    val priority: List<TransactionCategory> = listOf(
        TransactionCategory.SAVINGS, TransactionCategory.TRANSFERS, TransactionCategory.SUPPLIERS, TransactionCategory.PETS, TransactionCategory.GIFTS, TransactionCategory.EDUCATION, TransactionCategory.HEALTH, TransactionCategory.TRAVEL,
        TransactionCategory.SUBSCRIPTIONS, TransactionCategory.UTILITIES, TransactionCategory.HOUSING, TransactionCategory.TRANSPORT, TransactionCategory.GROCERIES, TransactionCategory.CLOTHING, TransactionCategory.GOING_OUT,
        TransactionCategory.ENTERTAINMENT, TransactionCategory.FOOD, TransactionCategory.SHOPPING,
    
    )

    private class Keyword(val words: List<String>, val exact: Boolean, val category: TransactionCategory) {
        val length: Int = words.joinToString(" ").swiftCount()
    }

    private val compiled: List<Keyword> by lazy {
        keywordsByCategory.flatMap { (category, keywords) -> keywords.mapNotNull { compile(it, category) } }
    }

    private val compiledIncome: List<Keyword> by lazy {
        incomeKeywords.mapNotNull { compile(it, TransactionCategory.INCOME) }
    }

    private fun compile(raw: String, category: TransactionCategory): Keyword? {
        val forcedExact = raw.startsWith("=")
        val text = if (forcedExact) raw.drop(1) else raw
        val words = normalizedWords(text)
        if (words.isEmpty()) return null
        val exact = forcedExact || (words.size == 1 && words[0].swiftCount() <= 3)
        return Keyword(words, exact, category)
    }

    /**
     * La categoria sugerida para [text], o null si nada coincide.
     * @param isInflow true si el movimiento es una entrada: las palabras de ingreso ganan.
     */
    fun category(text: String, isInflow: Boolean): TransactionCategory? {
        val words = normalizedWords(text)
        if (words.joinToString("").swiftCount() < 2) return null

        if (isInflow && bestMatch(words, compiledIncome) != null) return TransactionCategory.INCOME

        bestMatch(words, compiled)?.let { return it }

        if (isInflow) return null
        // Respaldo: el adivinador de comercios conoce otros nombres de tiendas.
        return MerchantCategoryGuesser.category(text)
    }

    private fun bestMatch(words: List<String>, keywords: List<Keyword>): TransactionCategory? {
        // 1. Frases de varias palabras.
        val phrase = keywords
            .filter { it.words.size > 1 && matches(it, words) }
            .sortedWith(
                compareByDescending<Keyword> { it.words.size }
                    .thenByDescending { it.length }
                    .thenBy { rank(it.category) }
            )
            .firstOrNull()
        if (phrase != null) return phrase.category

        // 2. Palabras sueltas: para cada palabra, la palabra clave mas larga.
        val candidates = mutableListOf<TransactionCategory>()
        val singles = keywords.filter { it.words.size == 1 }
        for (word in words) {
            val best = singles
                .filter { wordMatches(word, it.words[0], it.exact) }
                .sortedWith(compareByDescending<Keyword> { it.length }.thenBy { rank(it.category) })
                .firstOrNull()
            if (best != null) candidates.add(best.category)
        }
        return candidates.minByOrNull { rank(it) }
    }

    private fun rank(category: TransactionCategory): Int =
        priority.indexOf(category).let { if (it < 0) priority.size else it }

    /** Las palabras de la frase, seguidas; la ultima puede ser solo el inicio (salvo frases exactas). */
    private fun matches(keyword: Keyword, words: List<String>): Boolean {
        val count = keyword.words.size
        if (words.size < count) return false
        for (start in 0..(words.size - count)) {
            var ok = true
            for (offset in 0 until count) {
                val word = words[start + offset]
                val key = keyword.words[offset]
                val isLast = offset == count - 1
                if (isLast && !keyword.exact) {
                    if (!word.startsWith(key)) { ok = false; break }
                } else if (word != key) {
                    ok = false; break
                }
            }
            if (ok) return true
        }
        return false
    }

    private fun wordMatches(word: String, keyword: String, exact: Boolean): Boolean =
        if (exact) word == keyword else word.startsWith(keyword)

    /** Sin tildes, en minusculas, solo letras/numeros. */
    fun normalizedWords(text: String): List<String> = text.foldedLowercase().alphanumericWords()

    /** Palabras normalizadas separadas por un espacio, con espacio al inicio y al final. */
    fun normalizedPadded(text: String): String = " " + normalizedWords(text).joinToString(" ") + " "
}
