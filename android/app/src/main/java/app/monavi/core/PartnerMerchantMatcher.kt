package app.monavi.core

import java.text.Normalizer
import java.util.Locale

// Port de MonAvi/Core/PartnerMerchantMatcher.swift

/**
 * Compara el nombre de comercio que llega de un aviso de pago ("SUPER 99
 * VIA ESPAÑA") con los comercios aliados, sin mayusculas ni tildes.
 */
object PartnerMerchantMatcher {
    const val MINIMUM_LENGTH = 3

    /** Sin mayusculas, tildes ni ancho; solo palabras alfanumericas separadas por un espacio. */
    fun normalized(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFKD).replace(Regex("\\p{M}+"), "")
            .lowercase(Locale.ROOT)
            .alphanumericWords()
            .joinToString(" ")

    /** El primer aliado cuyo nombre aparece dentro del comercio pagado (o viceversa); el mas largo primero. */
    fun match(merchant: String, partnerNames: List<String>): String? {
        val paid = normalized(merchant)
        if (paid.swiftCount() < MINIMUM_LENGTH) return null
        return partnerNames
            .sortedByDescending { it.swiftCount() }
            .firstOrNull { name ->
                val partner = normalized(name)
                partner.swiftCount() >= MINIMUM_LENGTH && (paid.contains(partner) || partner.contains(paid))
            }
    }
}
