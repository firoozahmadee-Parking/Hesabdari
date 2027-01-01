package com.firoozahmadee.hesabdari.data

import org.json.JSONArray
import org.json.JSONObject

class LedgerStore(private val dao: LedgerStateDao) {
    suspend fun load(): LedgerData {
        val raw = dao.read()?.payload ?: return LedgerData()
        return runCatching { decode(JSONObject(raw)) }.getOrElse { LedgerData() }
    }

    suspend fun save(data: LedgerData) {
        dao.write(LedgerStateEntity(payload = encode(data).toString()))
    }

    fun exportJson(data: LedgerData): String = encode(data).toString(2)

    fun importJson(raw: String): LedgerData = decode(JSONObject(raw))

    private fun encode(data: LedgerData): JSONObject = JSONObject().apply {
        put("formatVersion", 1)
        put("mainCurrency", data.mainCurrency)
        put("currencies", JSONArray().apply {
            data.currencies.forEach { put(JSONObject().put("code", it.code).put("name", it.name)) }
        })
        put("incomeCategories", JSONArray(data.incomeCategories))
        put("expenseCategories", JSONArray(data.expenseCategories))
        put("transactions", JSONArray().apply {
            data.transactions.forEach { tx ->
                put(JSONObject().apply {
                    put("id", tx.id); put("createdAt", tx.createdAt); put("date", tx.date)
                    put("type", tx.type.name); put("amount", tx.amount); put("currency", tx.currency)
                    put("account", tx.account.name); put("toAccount", tx.toAccount?.name)
                    put("category", tx.category); put("note", tx.note)
                    put("giveCurrency", tx.giveCurrency); put("giveAmount", tx.giveAmount)
                    put("getCurrency", tx.getCurrency); put("getAmount", tx.getAmount)
                })
            }
        })
        put("loans", loansJson(data.loans))
        put("managerLoans", loansJson(data.managerLoans))
        put("managerEntries", JSONArray().apply {
            data.managerEntries.forEach { entry ->
                put(JSONObject().apply {
                    put("id", entry.id); put("type", entry.type.name); put("amount", entry.amount)
                    put("currency", entry.currency); put("date", entry.date); put("note", entry.note)
                    put("createdAt", entry.createdAt)
                })
            }
        })
    }

    private fun loansJson(loans: List<Loan>) = JSONArray().apply {
        loans.forEach { loan ->
            put(JSONObject().apply {
                put("id", loan.id); put("kind", loan.kind.name); put("name", loan.name)
                put("phone", loan.phone); put("amount", loan.amount); put("currency", loan.currency)
                put("date", loan.date); put("account", loan.account.name); put("note", loan.note)
                put("createdAt", loan.createdAt)
                put("payments", JSONArray().apply {
                    loan.payments.forEach { payment ->
                        put(JSONObject().apply {
                            put("id", payment.id); put("amount", payment.amount); put("date", payment.date)
                            put("account", payment.account.name); put("note", payment.note)
                            put("createdAt", payment.createdAt)
                        })
                    }
                })
            })
        }
    }

    private fun decode(root: JSONObject): LedgerData {
        fun account(value: String?, fallback: Account = Account.CASH): Account = when (value?.lowercase()) {
            "cash" -> Account.CASH
            "exchange" -> Account.EXCHANGE
            "bank" -> Account.BANK
            "personal" -> Account.PERSONAL
            else -> runCatching { Account.valueOf(value ?: fallback.name) }.getOrDefault(fallback)
        }
        fun transactionType(value: String, category: String = ""): TransactionType? = when (value.lowercase()) {
            "income" -> if (category == "موجودی اول دوره") TransactionType.OPENING else TransactionType.INCOME
            "expense" -> TransactionType.EXPENSE
            "transfer" -> TransactionType.TRANSFER
            "opening" -> TransactionType.OPENING
            "exchange", "legacy_exchange" -> TransactionType.LEGACY_EXCHANGE
            else -> null
        }
        fun array(name: String) = root.optJSONArray(name) ?: JSONArray()
        val currencies = buildList {
            val a = array("currencies")
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val code = o.optString("code")
                val title = o.optString("name")
                if (code.isNotBlank() && title.isNotBlank()) add(Currency(code, title))
            }
        }.ifEmpty { LedgerData().currencies }

        val transactions = buildList {
            val a = array("transactions")
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val type = transactionType(o.optString("type"), o.optString("category")) ?: continue
                val id = o.optString("id")
                val date = o.optString("date")
                val amount = o.optLong("amount")
                if (id.isBlank() || !validDate(date) || (type != TransactionType.LEGACY_EXCHANGE && amount <= 0)) continue
                add(LedgerTransaction(
                    id = id, createdAt = o.optLong("createdAt"), date = date, type = type,
                    amount = amount, currency = o.optString("currency", "AFN"),
                    account = account(o.optString("account")), toAccount = o.optString("toAccount").takeIf { it.isNotBlank() }?.let { account(it) },
                    category = o.optString("category"), note = o.optString("note"),
                    giveCurrency = o.optString("giveCurrency"), giveAmount = o.optLong("giveAmount"),
                    getCurrency = o.optString("getCurrency"), getAmount = o.optLong("getAmount")
                ))
            }
        }

        fun readLoans(name: String, personal: Boolean): List<Loan> {
            val a = array(name)
            return buildList {
                for (i in 0 until a.length()) {
                    val o = a.optJSONObject(i) ?: continue
                    val kind = when (o.optString("kind").lowercase()) { "given" -> LoanKind.GIVEN; "taken" -> LoanKind.TAKEN; else -> continue }
                    val id = o.optString("id"); val date = o.optString("date"); val amount = o.optLong("amount")
                    if (id.isBlank() || o.optString("name").isBlank() || !validDate(date) || amount <= 0) continue
                    val payments = buildList {
                        val pa = o.optJSONArray("payments") ?: JSONArray()
                        for (j in 0 until pa.length()) {
                            val p = pa.optJSONObject(j) ?: continue
                            if (p.optLong("amount") > 0 && validDate(p.optString("date"))) add(
                                LoanPayment(p.optString("id"), p.optLong("amount"), p.optString("date"),
                                    if (personal) Account.PERSONAL else account(p.optString("account")),
                                    p.optString("note"), p.optLong("createdAt"))
                            )
                        }
                    }
                    if (payments.sumOf { it.amount } > amount) continue
                    add(Loan(id, kind, o.optString("name"), o.optString("phone"), amount,
                        o.optString("currency", "AFN"), date,
                        if (personal) Account.PERSONAL else account(o.optString("account")),
                        o.optString("note"), payments, o.optLong("createdAt")))
                }
            }
        }

        val managerEntries = buildList {
            val a = array("managerEntries")
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val type = transactionType(o.optString("type")) ?: continue
                if (type !in setOf(TransactionType.INCOME, TransactionType.EXPENSE)) continue
                if (o.optLong("amount") <= 0 || !validDate(o.optString("date"))) continue
                add(ManagerEntry(o.optString("id"), type, o.optLong("amount"),
                    o.optString("currency", "AFN"), o.optString("date"), o.optString("note"), o.optLong("createdAt")))
            }
        }
        val main = root.optString("mainCurrency", "AFN").takeIf { code -> currencies.any { it.code == code } } ?: currencies.first().code
        return LedgerData(
            transactions = transactions,
            loans = readLoans("loans", false),
            managerLoans = readLoans("managerLoans", true),
            managerEntries = managerEntries,
            currencies = currencies,
            incomeCategories = strings(if (root.has("incomeCategories")) array("incomeCategories") else array("incomeCats")).filterNot { it == "موجودی اول دوره" }.ifEmpty { LedgerData().incomeCategories },
            expenseCategories = strings(if (root.has("expenseCategories")) array("expenseCategories") else array("expenseCats")).ifEmpty { LedgerData().expenseCategories },
            mainCurrency = main
        )
    }

    private fun strings(array: JSONArray) = buildList {
        for (i in 0 until array.length()) array.optString(i).takeIf { it.isNotBlank() }?.let(::add)
    }

    private fun validDate(value: String): Boolean =
        Regex("^\\d{4}/\\d{2}/\\d{2}$").matches(value) && value.substring(5, 7).toIntOrNull()?.let { it in 1..12 } == true &&
            value.substring(8, 10).toIntOrNull()?.let { it in 1..31 } == true
}
