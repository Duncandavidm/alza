package app.monavi.core

import app.monavi.data.model.TransactionCategory
import app.monavi.data.model.UserCategory
import java.util.Locale

// Port de CategoryDisplay (MonAvi/Core/UserCategoriesStore.swift) sin los colores de SwiftUI.

/** Emoji y nombre de una categoría: las fijas y las propias de la persona (en caché). */
object CategoryDisplay {
    @Volatile private var emojiByKey: Map<String, Pair<String, String>> = emptyMap()

    fun updateCache(categories: List<UserCategory>) {
        emojiByKey = categories.associate { key(it.name) to (it.name to it.emoji) }
    }

    private fun key(name: String): String = name.trimSwift().lowercase(Locale.ROOT)

    private fun custom(raw: String?): Pair<String, String>? {
        if (raw == null || raw.trimSwift().isEmpty()) return null
        return emojiByKey[key(raw)]
    }

    /** null si el texto no es una categoría conocida (fija ni propia). */
    fun emoji(raw: String?): String? {
        TransactionCategory.fromRaw(raw ?: "")?.let { return it.emoji }
        return custom(raw)?.second
    }

    /** Nombre para mostrar: las fijas en el idioma de la app; las propias tal como las escribió. */
    fun label(raw: String?): String {
        TransactionCategory.fromRaw(raw ?: "")?.let { return it.displayName }
        return name(raw) ?: L("Sin categoría")
    }

    /** El nombre a mostrar, o null si no hay categoría. */
    fun name(raw: String?): String? {
        TransactionCategory.fromRaw(raw ?: "")?.let { return it.raw }
        custom(raw)?.let { return it.first }
        val trimmed = raw?.trimSwift() ?: ""
        return trimmed.ifEmpty { null }
    }

    fun isCustom(raw: String?): Boolean = TransactionCategory.fromRaw(raw ?: "") == null && custom(raw) != null
}
