package com.firoozahmadee.hesabdari.data

data class Currency(val code: String, val name: String)

enum class Account(val title: String) {
    CASH("صندوق نقدی"), EXCHANGE("موجودی نزد صرافی"), BANK("موجودی بانکی"), PERSONAL("حساب شخصی")
}

enum class TransactionType { INCOME, EXPENSE, TRANSFER, OPENING, LEGACY_EXCHANGE }

data class LedgerTransaction(
    val id: String,
    val createdAt: Long,
    val date: String,
    val type: TransactionType,
    val amount: Long = 0,
    val currency: String = "AFN",
    val account: Account = Account.CASH,
    val toAccount: Account? = null,
    val category: String = "",
    val note: String = "",
    val giveCurrency: String = "",
    val giveAmount: Long = 0,
    val getCurrency: String = "",
    val getAmount: Long = 0
)

enum class LoanKind { GIVEN, TAKEN }

data class LoanPayment(
    val id: String,
    val amount: Long,
    val date: String,
    val account: Account = Account.CASH,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class Loan(
    val id: String,
    val kind: LoanKind,
    val name: String,
    val phone: String = "",
    val amount: Long,
    val currency: String = "AFN",
    val date: String,
    val account: Account = Account.CASH,
    val note: String = "",
    val payments: List<LoanPayment> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
) {
    val paid: Long get() = payments.sumOf { it.amount }
    val remaining: Long get() = (amount - paid).coerceAtLeast(0)
}

data class ManagerEntry(
    val id: String,
    val type: TransactionType,
    val amount: Long,
    val currency: String = "AFN",
    val date: String,
    val note: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class LedgerData(
    val transactions: List<LedgerTransaction> = emptyList(),
    val loans: List<Loan> = emptyList(),
    val managerLoans: List<Loan> = emptyList(),
    val managerEntries: List<ManagerEntry> = emptyList(),
    val currencies: List<Currency> = listOf(
        Currency("AFN", "افغانی"),
        Currency("IRR", "ریال"),
        Currency("USD", "دالر"),
        Currency("PKR", "کلدار")
    ),
    val incomeCategories: List<String> = listOf("عواید روزانه", "اشتراک ماهانه", "خدمات جانبی", "سایر"),
    val expenseCategories: List<String> = listOf("مصارف عمومی", "حقوق کارکنان", "برق و آب", "اجاره", "تعمیر و نگهداری", "سایر"),
    val mainCurrency: String = "AFN"
)
