package com.firoozahmadee.hesabdari.data

data class AccountBalances(
    val values: Map<Account, Map<String, Long>>
) {
    fun get(account: Account, currency: String): Long = values[account]?.get(currency) ?: 0L
}

data class PeriodReport(
    val incomeTotal: Long,
    val expenseTotal: Long,
    val net: Long,
    val incomeCount: Int,
    val expenseCount: Int,
    val openingTotal: Long,
    val transferCount: Int,
    val incomeByCategory: Map<String, Long>,
    val expenseByCategory: Map<String, Long>
)

object LedgerCalculator {
    private data class Effect(val account: Account, val currency: String, val amount: Long)

    private fun effects(tx: LedgerTransaction): List<Effect> = when (tx.type) {
        TransactionType.INCOME, TransactionType.OPENING ->
            listOf(Effect(tx.account, tx.currency, tx.amount))
        TransactionType.EXPENSE ->
            listOf(Effect(tx.account, tx.currency, -tx.amount))
        TransactionType.TRANSFER -> listOf(
            Effect(tx.account, tx.currency, -tx.amount),
            Effect(tx.toAccount ?: if (tx.account == Account.CASH) Account.EXCHANGE else Account.CASH, tx.currency, tx.amount)
        )
        TransactionType.LEGACY_EXCHANGE -> listOf(
            Effect(tx.account, tx.giveCurrency, -tx.giveAmount),
            Effect(tx.account, tx.getCurrency, tx.getAmount)
        )
    }

    fun balances(data: LedgerData, excludingTransactionId: String? = null): AccountBalances {
        val result = mutableMapOf<Account, MutableMap<String, Long>>()
        Account.entries.forEach { result[it] = mutableMapOf() }
        data.transactions.filterNot { it.id == excludingTransactionId }.forEach { tx ->
            effects(tx).forEach { e ->
                val row = result.getOrPut(e.account) { mutableMapOf() }
                row[e.currency] = (row[e.currency] ?: 0L) + e.amount
            }
        }
        data.loans.forEach { loan ->
            val startSign = if (loan.kind == LoanKind.GIVEN) -1L else 1L
            val row = result.getOrPut(loan.account) { mutableMapOf() }
            row[loan.currency] = (row[loan.currency] ?: 0L) + startSign * loan.amount
            loan.payments.forEach { payment ->
                val paymentSign = if (loan.kind == LoanKind.GIVEN) 1L else -1L
                val pRow = result.getOrPut(payment.account) { mutableMapOf() }
                pRow[loan.currency] = (pRow[loan.currency] ?: 0L) + paymentSign * payment.amount
            }
        }
        return AccountBalances(result.mapValues { it.value.toMap() })
    }

    fun periodReport(data: LedgerData, from: String, to: String, currency: String): PeriodReport {
        val rows = data.transactions.filter { it.date >= from && it.date <= to }
        val incomes = rows.filter { it.type == TransactionType.INCOME && it.currency == currency }
        val expenses = rows.filter { it.type == TransactionType.EXPENSE && it.currency == currency }
        val opening = rows.filter { it.type == TransactionType.OPENING && it.currency == currency }.sumOf { it.amount }
        val transfers = rows.count { it.type == TransactionType.TRANSFER && it.currency == currency }
        val incomeTotal = incomes.sumOf { it.amount }
        val expenseTotal = expenses.sumOf { it.amount }
        return PeriodReport(
            incomeTotal = incomeTotal,
            expenseTotal = expenseTotal,
            net = incomeTotal - expenseTotal,
            incomeCount = incomes.size,
            expenseCount = expenses.size,
            openingTotal = opening,
            transferCount = transfers,
            incomeByCategory = incomes.groupBy { it.category.ifBlank { "بدون دسته" } }.mapValues { it.value.sumOf(LedgerTransaction::amount) },
            expenseByCategory = expenses.groupBy { it.category.ifBlank { "بدون دسته" } }.mapValues { it.value.sumOf(LedgerTransaction::amount) }
        )
    }

    fun insufficientBalance(data: LedgerData, transaction: LedgerTransaction): String? {
        val current = balances(data)
        val effects = effects(transaction)
        val messages = effects.filter { it.amount < 0 }.mapNotNull { effect ->
            val combined = effects.filter { it.account == effect.account && it.currency == effect.currency }.sumOf { it.amount }
            val after = current.get(effect.account, effect.currency) + combined
            if (after < 0L) "موجودی ${effect.account.title} در ارز ${effect.currency} کافی نیست؛ مانده پس از ثبت ${after} می‌شود." else null
        }
        return messages.distinct().joinToString("\n").ifBlank { null }
    }

    fun formatNumber(value: Long): String {
        val raw = "%,d".format(kotlin.math.abs(value))
        val digits = "۰۱۲۳۴۵۶۷۸۹"
        val localized = raw.map { if (it in '0'..'9') digits[it - '0'] else it }.joinToString("")
        return (if (value < 0) "−" else "") + localized
    }
}
