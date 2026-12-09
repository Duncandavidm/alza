package app.monavi.core.rewards

import app.monavi.core.localizedCaseInsensitiveCompare
import app.monavi.data.model.BrandCampaign
import java.time.Instant

/** Parte pura de `BrandCampaignsRepository` (Core/Supabase/BrandCampaignsRepository.swift). */
object BrandCampaigns {
    /**
     * Filtra por fechas (por si el servidor aun no las aplica) y ordena: las
     * que vencen antes primero, las sin fecha al final (por marca).
     */
    fun current(campaigns: List<BrandCampaign>, now: Instant): List<BrandCampaign> =
        campaigns
            .filter { c -> (c.startsAt?.let { !it.isAfter(now) } ?: true) && (c.endsAt?.let { !it.isBefore(now) } ?: true) }
            .sortedWith { lhs, rhs ->
                val l = lhs.endsAt
                val r = rhs.endsAt
                when {
                    l != null && r != null -> l.compareTo(r)
                    l != null -> -1
                    r != null -> 1
                    else -> localizedCaseInsensitiveCompare(lhs.brand, rhs.brand)
                }
            }
}
