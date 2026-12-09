package app.monavi.core

import app.monavi.data.model.Account
import app.monavi.data.model.AccountType

// Port de la parte local de MonAvi/Core/PrimaryAccount.swift (guardarla en
// el servidor lo hace AccountsRepository.setPrimaryAccount).

/** Cuenta principal (1.1.2): la que la persona más usa, en caché para leerla al instante. */
object PrimaryAccount {
    private const val KEY = "monavi.primaryAccountId"

    var store: KeyValueStore
        get() = MonAviStores.standard
        set(value) { MonAviStores.standard = value }

    val id: String? get() = store.getString(KEY)

    /** La guarda en caché (la del servidor manda al abrir la app). */
    fun cache(id: String?) {
        if (id != null) store.putString(KEY, id) else store.remove(KEY)
    }

    /**
     * La cuenta a usar por defecto: la principal si sigue en la lista; si
     * no, la primera del día a día (ni ahorros ni tarjetas); si no, la primera.
     */
    fun defaultAccount(accounts: List<Account>): Account? {
        val primaryId = id
        if (primaryId != null) accounts.firstOrNull { it.id.equals(primaryId, ignoreCase = true) }?.let { return it }
        return accounts.firstOrNull { !it.type.isReserve && !it.type.isLiability } ?: accounts.firstOrNull()
    }

    /** Un ingreso nunca va a una tarjeta ni a un préstamo, y un gasto nunca a un préstamo. */
    fun defaultAccount(accounts: List<Account>, isInflow: Boolean): Account? {
        val eligible = accounts.filter { if (isInflow) !it.type.isLiability else it.type != AccountType.LOAN }
        return defaultAccount(eligible) ?: defaultAccount(accounts)
    }

    /** Principal primero; las demás en su orden. */
    fun sorted(accounts: List<Account>): List<Account> {
        val primaryId = id ?: return accounts
        val index = accounts.indexOfFirst { it.id.equals(primaryId, ignoreCase = true) }
        if (index < 0) return accounts
        val result = accounts.toMutableList()
        val primary = result.removeAt(index)
        result.add(0, primary)
        return result
    }
}
