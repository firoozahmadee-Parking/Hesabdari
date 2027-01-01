package com.firoozahmadee.hesabdari

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.firoozahmadee.hesabdari.data.*
import kotlinx.coroutines.launch
import java.util.UUID

class MainActivity : ComponentActivity() {
    private lateinit var store: LedgerStore
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = LedgerStore(LedgerDatabase.get(this).stateDao())
        lifecycleScope.launch {
            val initial = store.load()
            setContent {
                MaterialTheme(colorScheme = lightColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF1D4ED8))) {
                    LedgerApp(initial, onSave = { next -> lifecycleScope.launch { store.save(next) } })
                }
            }
        }
    }
}

private enum class Page(val title: String) {
    HOME("خانه"), TRANSACTIONS("معاملات"), LOANS("قرض و طلب"), MANAGER("حساب شخصی"), REPORTS("گزارشات"), SETTINGS("تنظیمات")
}

@Composable
private fun LedgerApp(initial: LedgerData, onSave: (LedgerData) -> Unit) {
    var data by remember { mutableStateOf(initial) }
    var page by remember { mutableStateOf(Page.HOME) }
    var dialog by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var txType by remember { mutableStateOf(TransactionType.INCOME) }
    var loanKind by remember { mutableStateOf(LoanKind.GIVEN) }
    var managerType by remember { mutableStateOf(TransactionType.INCOME) }
    var editName by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf(JalaliDate.today()) }
    var currency by remember { mutableStateOf("AFN") }
    var account by remember { mutableStateOf(Account.CASH) }
    var targetAccount by remember { mutableStateOf(Account.EXCHANGE) }
    var selectedLoan by remember { mutableStateOf<Loan?>(null) }

    fun update(next: LedgerData) { data = next; onSave(next) }
    fun resetForm() {
        editName = ""; amountText = ""; noteText = ""; dateText = JalaliDate.today()
        currency = data.mainCurrency; account = Account.CASH; targetAccount = Account.EXCHANGE
    }
    fun showDialog(which: String) { resetForm(); dialog = which }
    fun amount(): Long? = amountText.toEnglishDigits().replace(",", "").toLongOrNull()?.takeIf { it > 0 }

    Scaffold(
        topBar = {
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("بسم الله الرحمن الرحیم", fontSize = 14.sp, color = MaterialTheme.colorScheme.primary)
                Text("حسابداری آسان", fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text(page.title, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        bottomBar = {
            NavigationBar {
                listOf(Page.HOME, Page.TRANSACTIONS, Page.LOANS, Page.REPORTS, Page.SETTINGS).forEach { item ->
                    NavigationBarItem(
                        selected = page == item,
                        onClick = { page = item },
                        icon = { Text(when(item) { Page.HOME -> "⌂"; Page.TRANSACTIONS -> "⇄"; Page.LOANS -> "◷"; Page.REPORTS -> "▤"; else -> "⚙" }, fontSize = 19.sp) },
                        label = { Text(item.title, fontSize = 10.sp) }
                    )
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 14.dp)) {
            when (page) {
                Page.HOME -> HomePage(data, onNavigate = { page = it }, onAdd = { showDialog(it) })
                Page.TRANSACTIONS -> TransactionsPage(data, onAdd = { showDialog("transaction") }, onDelete = { tx ->
                    update(data.copy(transactions = data.transactions.filterNot { it.id == tx.id }))
                })
                Page.LOANS -> LoansPage(data, onAddGiven = { loanKind = LoanKind.GIVEN; showDialog("loan") },
                    onAddTaken = { loanKind = LoanKind.TAKEN; showDialog("loan") },
                    onPay = { loan -> selectedLoan = loan; showDialog("payment") },
                    onDelete = { loan -> update(data.copy(loans = data.loans.filterNot { it.id == loan.id })) })
                Page.MANAGER -> ManagerPage(data, onAdd = { managerType = it; showDialog("manager") })
                Page.REPORTS -> ReportsPage(data)
                Page.SETTINGS -> SettingsPage(data, onExport = { message = storeSafeExport(data) })
            }
        }
    }

    if (dialog.isNotBlank()) {
        val title = when(dialog) {
            "transaction" -> "ثبت معامله"
            "loan" -> if (loanKind == LoanKind.GIVEN) "ثبت قرض پرداختی" else "ثبت قرض دریافتی"
            "payment" -> "ثبت بازپرداخت"
            else -> if (managerType == TransactionType.INCOME) "درآمد شخصی" else "مصرف شخصی"
        }
        AlertDialog(
            onDismissRequest = { dialog = "" },
            title = { Text(title, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth()) },
            text = {
                Column(Modifier.fillMaxWidth().heightIn(max = 470.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    when(dialog) {
                        "transaction" -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(TransactionType.INCOME, TransactionType.EXPENSE, TransactionType.TRANSFER).forEach { t ->
                                    FilterChip(selected = txType == t, onClick = { txType = t }, label = { Text(when(t) { TransactionType.INCOME -> "درآمد"; TransactionType.EXPENSE -> "مصارف"; else -> "انتقال" }) })
                                }
                            }
                            if (txType != TransactionType.TRANSFER) {
                                OutlinedTextField(value = noteText, onValueChange = { noteText = it }, label = { Text("دسته‌بندی / توضیحات") }, modifier = Modifier.fillMaxWidth())
                            }
                        }
                        "loan" -> OutlinedTextField(value = editName, onValueChange = { editName = it }, label = { Text("نام شخص") }, modifier = Modifier.fillMaxWidth())
                        "payment" -> Text("شخص: ${selectedLoan?.name ?: ""} — باقی‌مانده: ${selectedLoan?.remaining?.let(LedgerCalculator::formatNumber) ?: "۰"}")
                        else -> OutlinedTextField(value = noteText, onValueChange = { noteText = it }, label = { Text("توضیحات") }, modifier = Modifier.fillMaxWidth())
                    }
                    OutlinedTextField(value = amountText, onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch in "۰۱۲۳۴۵۶۷۸۹٠١٢٣٤٥٦٧٨٩," } },
                        label = { Text("مبلغ") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = dateText, onValueChange = { dateText = it }, label = { Text("تاریخ شمسی (سال/ماه/روز)") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        data.currencies.forEach { c ->
                            FilterChip(selected = currency == c.code, onClick = { currency = c.code }, label = { Text(c.name) })
                        }
                    }
                    if (dialog == "transaction" || dialog == "loan") {
                        Text("حساب", fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            listOf(Account.CASH, Account.EXCHANGE, Account.BANK).forEach { a ->
                                FilterChip(selected = account == a, onClick = { account = a }, label = { Text(a.title) })
                            }
                        }
                        if (dialog == "transaction" && txType == TransactionType.TRANSFER) {
                            Text("انتقال به")
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                listOf(Account.CASH, Account.EXCHANGE, Account.BANK).filter { it != account }.forEach { a ->
                                    FilterChip(selected = targetAccount == a, onClick = { targetAccount = a }, label = { Text(a.title) })
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val a = amount()
                    if (a == null || !JalaliDate.isValid(dateText)) { message = "مبلغ یا تاریخ معتبر نیست."; return@TextButton }
                    when(dialog) {
                        "transaction" -> {
                            val tx = LedgerTransaction(
                                id = UUID.randomUUID().toString(), createdAt = System.currentTimeMillis(),
                                date = dateText.toEnglishDigits(), type = txType, amount = a, currency = currency,
                                account = account, toAccount = if (txType == TransactionType.TRANSFER) targetAccount else null,
                                category = if (txType == TransactionType.INCOME) "درآمد" else if (txType == TransactionType.EXPENSE) "مصارف" else "",
                                note = noteText.trim()
                            )
                            val warning = if (txType == TransactionType.TRANSFER && !(account == Account.CASH && targetAccount == Account.EXCHANGE))
                                LedgerCalculator.insufficientBalance(data, tx) else null
                            if (warning != null) { message = warning; return@TextButton }
                            update(data.copy(transactions = listOf(tx) + data.transactions))
                        }
                        "loan" -> {
                            if (editName.isBlank()) { message = "نام شخص را وارد کنید."; return@TextButton }
                            val duplicate = data.loans.any { it.name.trim().equals(editName.trim(), ignoreCase = true) }
                            if (duplicate) { message = "این نام قبلاً ثبت شده است؛ برای همان شخص قرض جدید را در نسخه کامل از پرونده او ثبت کنید."; return@TextButton }
                            if (loanKind == LoanKind.GIVEN && a > LedgerCalculator.balances(data).get(account, currency)) {
                                message = "موجودی حساب برای پرداخت این قرض کافی نیست."; return@TextButton
                            }
                            val loan = Loan(UUID.randomUUID().toString(), loanKind, editName.trim(), amount = a, currency = currency,
                                date = dateText.toEnglishDigits(), account = account, note = noteText.trim())
                            update(data.copy(loans = listOf(loan) + data.loans))
                        }
                        "payment" -> {
                            val loan = selectedLoan ?: return@TextButton
                            if (a > loan.remaining) { message = "مبلغ از باقی‌مانده بیشتر است."; return@TextButton }
                            val payment = LoanPayment(UUID.randomUUID().toString(), a, dateText.toEnglishDigits(), loan.account, noteText.trim())
                            update(data.copy(loans = data.loans.map { if (it.id == loan.id) it.copy(payments = it.payments + payment) else it }))
                        }
                        else -> {
                            val entry = ManagerEntry(UUID.randomUUID().toString(), managerType, a, currency, dateText.toEnglishDigits(), noteText.trim())
                            update(data.copy(managerEntries = listOf(entry) + data.managerEntries))
                        }
                    }
                    dialog = ""
                }) { Text("ذخیره") }
            },
            dismissButton = { TextButton(onClick = { dialog = "" }) { Text("انصراف") } }
        )
    }

    if (message.isNotBlank()) AlertDialog(onDismissRequest = { message = "" }, confirmButton = {
        TextButton(onClick = { message = "" }) { Text("متوجه شدم") }
    }, text = { Text(message, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth()) })
}

@Composable
private fun HomePage(data: LedgerData, onNavigate: (Page) -> Unit, onAdd: (String) -> Unit) {
    val balances = LedgerCalculator.balances(data)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("موجودی حساب‌ها", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        listOf(Account.CASH, Account.EXCHANGE, Account.BANK).forEach { account ->
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Text(account.title, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    data.currencies.forEach { c ->
                        val amount = balances.get(account, c.code)
                        if (amount != 0L) Text("${LedgerCalculator.formatNumber(amount)} ${c.name}", fontWeight = FontWeight.SemiBold)
                    }
                    if (data.currencies.all { balances.get(account, it.code) == 0L }) Text("۰")
                }
            }
        }
        Text("ثبت سریع", fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onAdd("transaction") }, modifier = Modifier.weight(1f)) { Text("ثبت معامله") }
            OutlinedButton(onClick = { onAdd("loan") }, modifier = Modifier.weight(1f)) { Text("ثبت قرض") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onNavigate(Page.TRANSACTIONS) }, modifier = Modifier.weight(1f)) { Text("فهرست معاملات") }
            OutlinedButton(onClick = { onNavigate(Page.LOANS) }, modifier = Modifier.weight(1f)) { Text("قرض و طلب") }
        }
        OutlinedButton(onClick = { onNavigate(Page.MANAGER) }, modifier = Modifier.fillMaxWidth()) { Text("حساب شخصی مدیر") }
        Text("آخرین معاملات", fontWeight = FontWeight.Bold)
        data.transactions.take(5).forEach { tx ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(when(tx.type) { TransactionType.INCOME -> "درآمد"; TransactionType.EXPENSE -> "مصارف"; TransactionType.TRANSFER -> "انتقال"; else -> "ثبت قبلی" }, fontWeight = FontWeight.SemiBold)
                        Text(JalaliDate.display(tx.date), fontSize = 12.sp)
                    }
                    Text("${LedgerCalculator.formatNumber(tx.amount)} ${tx.currency}")
                }
            }
        }
    }
}

@Composable
private fun TransactionsPage(data: LedgerData, onAdd: () -> Unit, onDelete: (LedgerTransaction) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Text("ثبت معامله جدید") }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
            items(data.transactions, key = { it.id }) { tx ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tx.category.ifBlank { when(tx.type) { TransactionType.INCOME -> "درآمد"; TransactionType.EXPENSE -> "مصارف"; else -> "انتقال مالی" } }, fontWeight = FontWeight.SemiBold)
                            Text("${JalaliDate.display(tx.date)} • ${tx.account.title}", fontSize = 12.sp)
                            if (tx.note.isNotBlank()) Text(tx.note, fontSize = 12.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${LedgerCalculator.formatNumber(tx.amount)} ${tx.currency}")
                            TextButton(onClick = { onDelete(tx) }) { Text("حذف") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoansPage(data: LedgerData, onAddGiven: () -> Unit, onAddTaken: () -> Unit, onPay: (Loan) -> Unit, onDelete: (Loan) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = onAddGiven, modifier = Modifier.weight(1f)) { Text("ثبت قرض پرداختی") }
            OutlinedButton(onClick = onAddTaken, modifier = Modifier.weight(1f)) { Text("ثبت قرض دریافتی") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
            items(data.loans, key = { it.id }) { loan ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(loan.name, fontWeight = FontWeight.Bold)
                        Text(if (loan.kind == LoanKind.GIVEN) "طلب از شخص" else "بدهی به شخص")
                        Text("اصل: ${LedgerCalculator.formatNumber(loan.amount)} • پرداخت‌شده: ${LedgerCalculator.formatNumber(loan.paid)} • باقی‌مانده: ${LedgerCalculator.formatNumber(loan.remaining)} ${loan.currency}")
                        Text(JalaliDate.display(loan.date), fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { onPay(loan) }, enabled = loan.remaining > 0) { Text("ثبت بازپرداخت") }
                            TextButton(onClick = { onDelete(loan) }) { Text("حذف") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManagerPage(data: LedgerData, onAdd: (TransactionType) -> Unit) {
    val currency = data.mainCurrency
    val entries = data.managerEntries.filter { it.currency == currency }
    val income = entries.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
    val expense = entries.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
    Column(Modifier.fillMaxSize()) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text("مانده حساب شخصی", fontWeight = FontWeight.Bold)
                Text(LedgerCalculator.formatNumber(income - expense) + " " + currency, fontSize = 23.sp)
                Text("درآمد: ${LedgerCalculator.formatNumber(income)}   مصارف: ${LedgerCalculator.formatNumber(expense)}")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 10.dp)) {
            Button(onClick = { onAdd(TransactionType.INCOME) }, modifier = Modifier.weight(1f)) { Text("درآمد شخصی") }
            OutlinedButton(onClick = { onAdd(TransactionType.EXPENSE) }, modifier = Modifier.weight(1f)) { Text("مصرف شخصی") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(entries, key = { it.id }) { e ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column { Text(e.note.ifBlank { "ثبت شخصی" }); Text(JalaliDate.display(e.date), fontSize = 12.sp) }
                        Text("${if(e.type == TransactionType.INCOME) "+" else "−"}${LedgerCalculator.formatNumber(e.amount)} $currency")
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportsPage(data: LedgerData) {
    val report = LedgerCalculator.periodReport(data, "1200/01/01", "1600/12/31", data.mainCurrency)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("گزارش کلی • ${data.mainCurrency}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        SummaryCard("مجموع درآمد", report.incomeTotal)
        SummaryCard("مجموع مصارف", report.expenseTotal)
        SummaryCard("خالص درآمد", report.net)
        SummaryCard("موجودی‌های افتتاحیه", report.openingTotal)
        SummaryCard("تعداد انتقالات", report.transferCount.toLong())
        Text("درآمد به تفکیک دسته", fontWeight = FontWeight.Bold)
        report.incomeByCategory.forEach { (name, value) -> Text("$name: ${LedgerCalculator.formatNumber(value)}") }
        Text("مصارف به تفکیک دسته", fontWeight = FontWeight.Bold)
        report.expenseByCategory.forEach { (name, value) -> Text("$name: ${LedgerCalculator.formatNumber(value)}") }
        Text("یادآوری: این نسخه هنوز پیش‌نمایش و تولید PDF گزارش‌ها را تکمیل نکرده است.", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
    }
}

@Composable
private fun SummaryCard(title: String, value: Long) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title)
            Text(LedgerCalculator.formatNumber(value), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SettingsPage(data: LedgerData, onExport: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("ذخیره‌سازی محلی و آفلاین", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("اطلاعات ثبت‌شده در پایگاه داده Room همین دستگاه ذخیره می‌شود.")
        Text("تعداد معاملات: ${LedgerCalculator.formatNumber(data.transactions.size.toLong())}")
        Text("تعداد قرض و طلب: ${LedgerCalculator.formatNumber(data.loans.size.toLong())}")
        Text("پشتیبان‌گیری و بازیابی فایل هنوز در مرحله پیاده‌سازی است.")
    }
}

private fun storeSafeExport(data: LedgerData) = "برای خروجی پشتیبان، مرحله بعدی لازم است."
private fun String.toEnglishDigits(): String = map { ch -> when(ch) {
    in '۰'..'۹' -> '0' + (ch - '۰')
    in '٠'..'٩' -> '0' + (ch - '٠')
    else -> ch
} }.joinToString("")
