package app.monavi.core.categories

import app.monavi.core.foldingDiacritics
import app.monavi.data.model.TransactionCategory
import java.util.Locale

// Port de MonAvi/Core/MerchantCategoryGuesser.swift

/** Adivina la categoria de un gasto a partir del nombre del comercio, por palabras clave. */
object MerchantCategoryGuesser {
    /**
     * En iOS es un diccionario (orden sin garantia); aqui se recorre en el
     * orden en que esta escrito, para que el resultado sea siempre el mismo.
     */
    private val keywordsByCategory: List<Pair<TransactionCategory, List<String>>> = listOf(
        TransactionCategory.FOOD to listOf(
            "restaurante", "resto", "cafe", "café", "cafeteria", "starbucks", "mcdonald",
            "kfc", "burger", "pizza", "sushi", "panaderia", "super", "supermercado",
            "minimarket", "mini market", "grocery", "market", "comida", "bar", "cantina",
        ),
        TransactionCategory.TRANSPORT to listOf(
            "uber", "taxi", "cabify", "didi", "gasolina", "gas station", "estacion de servicio",
            "parking", "estacionamiento", "metro", "bus", "peaje", "combustible",
        ),
        TransactionCategory.ENTERTAINMENT to listOf(
            "cine", "cinema", "netflix", "spotify", "disney", "hbo", "teatro", "concierto",
            "boletos", "tickets", "juegos", "steam", "playstation", "xbox",
        ),
        TransactionCategory.HEALTH to listOf(
            "farmacia", "hospital", "clinica", "clínica", "doctor", "medico", "médico",
            "dental", "laboratorio", "pharmacy",
        ),
        TransactionCategory.HOUSING to listOf(
            "ferreteria", "ferretería", "electricidad", "acueducto", "agua", "alquiler",
            "renta", "mueble", "home depot", "hardware",
        ),
    )

    /** null si ninguna palabra clave coincide (se deja sin categoria). */
    fun category(merchant: String): TransactionCategory? {
        val normalized = merchant.foldingDiacritics().lowercase(Locale.ROOT)
        for ((category, keywords) in keywordsByCategory) {
            for (keyword in keywords) {
                if (normalized.contains(keyword.foldingDiacritics())) return category
            }
        }
        return null
    }
}
