package app.monavi.features.insights

import app.monavi.core.FinancialSnapshot
import app.monavi.core.insights.FinancialHealthInputs
import app.monavi.data.repo.AccountsRepository
import app.monavi.data.repo.DebtsRepository
import app.monavi.data.repo.ProfileRepository
import app.monavi.data.repo.RecurringRepository
import app.monavi.data.repo.TransactionsRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.ZonedDateTime

/**
 * Port de `FinancialHealthLoader` (FinancialHealthView.swift): junta pagos fijos, deudas,
 * cuentas, perfil y los movimientos de los últimos ~3 meses. Lo usan "Tu salud financiera",
 * la cuota sugerida de las metas y el aviso de sobreendeudamiento de Hoy.
 */
object FinancialHealthLoader {
    data class Result(val snapshot: FinancialSnapshot, val name: String)

    suspend fun load(userId: String): Result = coroutineScope {
        val since = ZonedDateTime.now().minusDays(92).toInstant()
        val recurring = async { RecurringRepository.fetchAllUnordered(userId) }
        val debts = async { DebtsRepository.fetchAllUnordered(userId) }
        val accounts = async { AccountsRepository.fetchAllUnordered(userId) }
        val profile = async { ProfileRepository.fetchHealthBits(userId) }
        val transactions = async { TransactionsRepository.fetchSince(userId, since, 3000) }
        val bits = profile.await()
        val snapshot = FinancialHealthInputs.snapshot(
            recurring = recurring.await(),
            debts = debts.await(),
            accounts = accounts.await(),
            transactions = transactions.await(),
            firstGoal = bits?.shortTermGoals?.firstOrNull { it.trim().isNotEmpty() },
            hasVariableIncome = bits?.hasVariableIncome ?: false,
        )
        val name = bits?.fullName?.split(" ")?.firstOrNull { it.isNotEmpty() } ?: ""
        Result(snapshot, name)
    }
}
