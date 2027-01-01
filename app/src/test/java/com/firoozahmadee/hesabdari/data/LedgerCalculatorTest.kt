package com.firoozahmadee.hesabdari.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LedgerCalculatorTest {
    @Test
    fun balancesIncludeTransactionsTransfersAndLoanPayments() {
        val data = LedgerData(
            transactions = listOf(
                LedgerTransaction("open", 1, "1405/01/01", TransactionType.OPENING, 1000),
                LedgerTransaction("expense", 2, "1405/01/02", TransactionType.EXPENSE, 200),
                LedgerTransaction("transfer", 3, "1405/01/03", TransactionType.TRANSFER, 100,
                    account = Account.CASH, toAccount = Account.BANK)
            ),
            loans = listOf(
                Loan("given", LoanKind.GIVEN, "الف", amount = 300, date = "1405/01/04",
                    payments = listOf(LoanPayment("p1", 100, "1405/01/05"))),
                Loan("taken", LoanKind.TAKEN, "ب", amount = 200, date = "1405/01/04",
                    payments = listOf(LoanPayment("p2", 50, "1405/01/05")))
            )
        )
        val balances = LedgerCalculator.balances(data)
        assertEquals(650L, balances.get(Account.CASH, "AFN"))
        assertEquals(100L, balances.get(Account.BANK, "AFN"))
    }

    @Test
    fun reportSeparatesIncomeAndExpensesByCurrencyAndCategory() {
        val data = LedgerData(transactions = listOf(
            LedgerTransaction("i1", 1, "1405/02/01", TransactionType.INCOME, 500, category = "فروش"),
            LedgerTransaction("i2", 2, "1405/02/02", TransactionType.INCOME, 250, category = "فروش"),
            LedgerTransaction("e1", 3, "1405/02/03", TransactionType.EXPENSE, 100, category = "برق"),
            LedgerTransaction("usd", 4, "1405/02/03", TransactionType.INCOME, 900, currency = "USD")
        ))
        val report = LedgerCalculator.periodReport(data, "1405/02/01", "1405/02/28", "AFN")
        assertEquals(750L, report.incomeTotal)
        assertEquals(100L, report.expenseTotal)
        assertEquals(650L, report.net)
        assertEquals(2, report.incomeCount)
        assertEquals(750L, report.incomeByCategory["فروش"])
    }
}
