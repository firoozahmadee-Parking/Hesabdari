package com.firoozahmadee.hesabdari

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.firoozahmadee.hesabdari.data.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

class MainActivity : ComponentActivity() {
    private lateinit var store: LedgerStore
    private val saveMutex = Mutex()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = LedgerStore(LedgerDatabase.get(this).stateDao())
        lifecycleScope.launch {
            val initial = store.load()
            setContent {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    MaterialTheme(colorScheme = lightColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF1D4ED8))) {
                        LedgerApp(initial, onSave = { next -> lifecycleScope.launch { saveMutex.withLock { store.save(next) } } })
                    }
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
    var phoneText by remember { mutableStateOf("") }
    var categoryText by remember { mutableStateOf("") }
    var transactionQuery by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf(JalaliDate.today()) }
    var currency by remember { mutableStateOf("AFN") }
    var account by remember { mutableStateOf(Account.CASH) }
    var targetAccount by remember { mutableStateOf(Account.EXCHANGE) }
    var selectedLoan by remember { mutableStateOf<Loan?>(null) }
    var selectedTransaction by remember { mutableStateOf<LedgerTransaction?>(null) }
    fun update(next: LedgerData) { data = next; onSave(next) }
    val context = LocalContext.current
    var backupPassword by remember { mutableStateOf("") }
    var backupDialogMode by remember { mutableStateOf("") }
    val createBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) {
            try {
                val json = LedgerStore(LedgerDatabase.get(context).stateDao()).exportJson(data)
                val encrypted = EncryptedBackup.encrypt(json, backupPassword.toCharArray())
                context.contentResolver.openOutputStream(uri)?.use { it.write(encrypted) }
                message = "نسخه پشتیبان رمزگذاری‌شده ذخیره شد."
            } catch (e: Exception) { message = e.message ?: "ذخیره پشتیبان ناموفق بود." }
        }
        backupPassword = ""
    }
    val openBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("خواندن فایل ممکن نشد.")
                val json = EncryptedBackup.decrypt(bytes, backupPassword.toCharArray())
                val restored = LedgerStore(LedgerDatabase.get(context).stateDao()).importJson(json)
                update(restored)
                message = "اطلاعات پشتیبان با موفقیت بازیابی شد."
            } catch (e: Exception) { message = e.message ?: "بازیابی پشتیبان ناموفق بود؛ رمز را بررسی کنید." }
        }
        backupPassword = ""
    }

    fun resetForm() {
        editName = ""; phoneText = ""; categoryText = ""; amountText = ""; noteText = ""; dateText = JalaliDate.today()
        currency = data.mainCurrency; account = Account.CASH; targetAccount = Account.EXCHANGE
    }
    fun showDialog(which: String) { resetForm(); dialog = which }
    fun amount(): Long? = amountText.toEnglishDigits().replace(",", "").toLongOrNull()?.takeIf { it > 0 }

    Scaffold(
        topBar = {
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("بسم الله الرحمن الرحیم", fontSize = 14.sp, color = MaterialTheme.colorScheme.primary)
                Text("حسابداری", fontSize = 23.sp, fontWeight = FontWeight.Bold)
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
                Page.TRANSACTIONS -> TransactionsPage(data, query = transactionQuery, onQueryChange = { transactionQuery = it }, onAdd = { selectedTransaction = null; showDialog("transaction") },
                    onEdit = { tx ->
                        selectedTransaction = tx
                        showDialog("transaction")
                        txType = tx.type; amountText = tx.amount.toString(); noteText = tx.note
                        dateText = tx.date; currency = tx.currency; account = tx.account
                        categoryText = tx.category; targetAccount = tx.toAccount ?: Account.EXCHANGE
                    },
                    onDelete = { tx -> update(data.copy(transactions = data.transactions.filterNot { it.id == tx.id })) })
                Page.LOANS -> LoansPage(data,
                    onAddGiven = { loanKind = LoanKind.GIVEN; showDialog("loan") },
                    onAddTaken = { loanKind = LoanKind.TAKEN; showDialog("loan") },
                    onPay = { loan -> selectedLoan = loan; showDialog("payment") },
                    onDelete = { loan -> update(data.copy(loans = data.loans.filterNot { it.id == loan.id })) },
                    onAddManagerGiven = { loanKind = LoanKind.GIVEN; showDialog("manager_loan") },
                    onAddManagerTaken = { loanKind = LoanKind.TAKEN; showDialog("manager_loan") },
                    onManagerPay = { loan -> selectedLoan = loan; showDialog("manager_payment") },
                    onManagerDelete = { loan -> update(data.copy(managerLoans = data.managerLoans.filterNot { it.id == loan.id })) })
                Page.MANAGER -> ManagerPage(data, onAdd = { managerType = it; showDialog("manager") })
                Page.REPORTS -> ReportsPage(data, onPdf = {
                    PdfReportExporter(context).print("گزارش حسابداری", reportHtml(data))
                })
                Page.SETTINGS -> SettingsPage(data,
                    onExport = { backupDialogMode = "export" },
                    onImport = { backupDialogMode = "import" })
            }
        }
    }

    if (dialog.isNotBlank()) {
        val title = when(dialog) {
            "transaction" -> "ثبت معامله"
            "loan", "manager_loan" -> if (loanKind == LoanKind.GIVEN) "ثبت قرض پرداختی" else "ثبت قرض دریافتی"
            "payment", "manager_payment" -> "ثبت بازپرداخت"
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
                                listOf(TransactionType.INCOME, TransactionType.EXPENSE, TransactionType.TRANSFER, TransactionType.OPENING).forEach { t ->
                                    FilterChip(selected = txType == t, onClick = { txType = t }, label = { Text(when(t) { TransactionType.INCOME -> "درآمد"; TransactionType.EXPENSE -> "مصارف"; TransactionType.TRANSFER -> "انتقال"; else -> "موجودی افتتاحیه" }) })
                                }
                            }
                            if (txType != TransactionType.TRANSFER) {
                                val categories = if (txType == TransactionType.INCOME) data.incomeCategories else if (txType == TransactionType.EXPENSE) data.expenseCategories else emptyList()
                                if (txType == TransactionType.INCOME || txType == TransactionType.EXPENSE) {
                                    Text("دسته‌بندی", fontWeight = FontWeight.SemiBold)
                                    categories.forEach { cat ->
                                        FilterChip(selected = categoryText == cat, onClick = { categoryText = cat }, label = { Text(cat) })
                                    }
                                    OutlinedTextField(value = categoryText, onValueChange = { categoryText = it }, label = { Text("دسته‌بندی دلخواه") }, modifier = Modifier.fillMaxWidth())
                                } else {
                                    OutlinedTextField(value = categoryText, onValueChange = { categoryText = it }, label = { Text("عنوان ثبت") }, modifier = Modifier.fillMaxWidth())
                                }
                                OutlinedTextField(value = noteText, onValueChange = { noteText = it }, label = { Text("توضیحات (اختیاری)") }, modifier = Modifier.fillMaxWidth())
                            }
                        }
                        "loan", "manager_loan" -> {
                            OutlinedTextField(value = editName, onValueChange = { editName = it }, label = { Text("نام شخص") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = phoneText, onValueChange = { phoneText = it }, label = { Text("شماره تماس (اختیاری)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = noteText, onValueChange = { noteText = it }, label = { Text("توضیحات (اختیاری)") }, modifier = Modifier.fillMaxWidth())
                        }
                        "payment", "manager_payment" -> Text("شخص: ${selectedLoan?.name ?: ""} — باقی‌مانده: ${selectedLoan?.remaining?.let(LedgerCalculator::formatNumber) ?: "۰"}")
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
                                id = selectedTransaction?.id ?: UUID.randomUUID().toString(), createdAt = selectedTransaction?.createdAt ?: System.currentTimeMillis(),
                                date = dateText.toEnglishDigits(), type = txType, amount = a, currency = currency,
                                account = account, toAccount = if (txType == TransactionType.TRANSFER) targetAccount else null,
                                category = categoryText.ifBlank { when (txType) { TransactionType.INCOME -> "درآمد"; TransactionType.EXPENSE -> "مصارف"; TransactionType.OPENING -> "موجودی افتتاحیه"; else -> "انتقال مالی" } },
                                note = noteText.trim()
                            )
                            val balanceData = selectedTransaction?.let { old -> data.copy(transactions = data.transactions.filterNot { it.id == old.id }) } ?: data
                            val warning = if (txType == TransactionType.TRANSFER && !(account == Account.CASH && targetAccount == Account.EXCHANGE))
                                LedgerCalculator.insufficientBalance(balanceData, tx) else null
                            if (warning != null) { message = warning; return@TextButton }
                            update(data.copy(transactions = if (selectedTransaction == null) listOf(tx) + data.transactions else data.transactions.map { if (it.id == tx.id) tx else it }))
                            selectedTransaction = null
                        }
                        "manager_loan" -> {
                            if (editName.isBlank()) { message = "نام شخص را وارد کنید."; return@TextButton }
                            val loan = Loan(UUID.randomUUID().toString(), loanKind, editName.trim(), phoneText.trim(), amount = a, currency = currency,
                                date = dateText.toEnglishDigits(), account = Account.PERSONAL, note = noteText.trim())
                            update(data.copy(managerLoans = listOf(loan) + data.managerLoans))
                        }
                        "manager_payment" -> {
                            val loan = selectedLoan ?: return@TextButton
                            if (a > loan.remaining) { message = "مبلغ از باقی‌مانده بیشتر است."; return@TextButton }
                            val payment = LoanPayment(UUID.randomUUID().toString(), a, dateText.toEnglishDigits(), Account.PERSONAL, noteText.trim())
                            update(data.copy(managerLoans = data.managerLoans.map { if (it.id == loan.id) it.copy(payments = it.payments + payment) else it }))
                        }
                        "loan" -> {
                            if (editName.isBlank()) { message = "نام شخص را وارد کنید."; return@TextButton }
                            val duplicate = data.loans.any { it.name.trim().equals(editName.trim(), ignoreCase = true) }
                            if (duplicate) { message = "این نام قبلاً ثبت شده است؛ برای همان شخص قرض جدید را در نسخه کامل از پرونده او ثبت کنید."; return@TextButton }
                            if (loanKind == LoanKind.GIVEN && a > LedgerCalculator.balances(data).get(account, currency)) {
                                message = "موجودی حساب برای پرداخت این قرض کافی نیست."; return@TextButton
                            }
                            val loan = Loan(UUID.randomUUID().toString(), loanKind, editName.trim(), phoneText.trim(), amount = a, currency = currency,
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

    if (backupDialogMode.isNotBlank()) AlertDialog(
        onDismissRequest = { backupDialogMode = ""; backupPassword = "" },
        title = { Text(if (backupDialogMode == "export") "رمزگذاری پشتیبان" else "رمز بازیابی پشتیبان") },
        text = {
            OutlinedTextField(
                value = backupPassword,
                onValueChange = { backupPassword = it },
                label = { Text("رمز پشتیبان (حداقل ۸ نویسه)") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = {
                if (backupPassword.length < 8) { message = "رمز باید دست‌کم ۸ نویسه باشد."; return@TextButton }
                val mode = backupDialogMode
                backupDialogMode = ""
                if (mode == "export") createBackupLauncher.launch("hesabdari-backup.hesab")
                else openBackupLauncher.launch(arrayOf("*/*"))
            }) { Text("ادامه") }
        },
        dismissButton = { TextButton(onClick = { backupDialogMode = ""; backupPassword = "" }) { Text("انصراف") } }
    )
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
private fun TransactionsPage(data: LedgerData, query: String, onQueryChange: (String) -> Unit, onAdd: () -> Unit, onEdit: (LedgerTransaction) -> Unit, onDelete: (LedgerTransaction) -> Unit) {
    val filtered = data.transactions.filter { tx ->
        val q = query.trim()
        q.isBlank() || listOf(tx.category, tx.note, tx.currency, tx.date, tx.amount.toString(), tx.account.title).any { it.contains(q, ignoreCase = true) }
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(value = query, onValueChange = onQueryChange, label = { Text("جستجو در معاملات") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Text("ثبت معامله جدید") }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
            items(filtered, key = { it.id }) { tx ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tx.category.ifBlank { when(tx.type) { TransactionType.INCOME -> "درآمد"; TransactionType.EXPENSE -> "مصارف"; else -> "انتقال مالی" } }, fontWeight = FontWeight.SemiBold)
                            Text("${JalaliDate.display(tx.date)} • ${tx.account.title}", fontSize = 12.sp)
                            if (tx.note.isNotBlank()) Text(tx.note, fontSize = 12.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${LedgerCalculator.formatNumber(tx.amount)} ${tx.currency}")
                            Row { TextButton(onClick = { onEdit(tx) }) { Text("ویرایش") }; TextButton(onClick = { onDelete(tx) }) { Text("حذف") } }
                        }
                    }
                }
            }
            if (filtered.isEmpty()) item { Text("معامله‌ای پیدا نشد.", modifier = Modifier.padding(16.dp)) }
        }
    }
}

@Composable
private fun LoansPage(data: LedgerData, onAddGiven: () -> Unit, onAddTaken: () -> Unit, onPay: (Loan) -> Unit, onDelete: (Loan) -> Unit,
    onAddManagerGiven: () -> Unit, onAddManagerTaken: () -> Unit, onManagerPay: (Loan) -> Unit, onManagerDelete: (Loan) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = onAddGiven, modifier = Modifier.weight(1f)) { Text("ثبت قرض پرداختی") }
            OutlinedButton(onClick = onAddTaken, modifier = Modifier.weight(1f)) { Text("ثبت قرض دریافتی") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
            item { Text("قرض و طلب حساب اصلی", fontWeight = FontWeight.Bold) }
            items(data.loans, key = { it.id }) { loan ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(loan.name, fontWeight = FontWeight.Bold)
                        Text(if (loan.kind == LoanKind.GIVEN) "طلب از شخص" else "بدهی به شخص")
                        Text("اصل: ${LedgerCalculator.formatNumber(loan.amount)} • پرداخت‌شده: ${LedgerCalculator.formatNumber(loan.paid)} • باقی‌مانده: ${LedgerCalculator.formatNumber(loan.remaining)} ${loan.currency}")
                        Text(JalaliDate.display(loan.date), fontSize = 12.sp)
                        if (loan.phone.isNotBlank()) Text("تماس: ${loan.phone}", fontSize = 12.sp)
                        if (loan.note.isNotBlank()) Text(loan.note, fontSize = 12.sp)
                        if (loan.payments.isNotEmpty()) {
                            Text("تاریخچه بازپرداخت‌ها", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            loan.payments.sortedByDescending { it.date }.forEach { payment ->
                                Text("• ${JalaliDate.display(payment.date)} — ${LedgerCalculator.formatNumber(payment.amount)} ${loan.currency} — ${payment.account.title}", fontSize = 12.sp)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { onPay(loan) }, enabled = loan.remaining > 0) { Text("ثبت بازپرداخت") }
                            TextButton(onClick = { onDelete(loan) }) { Text("حذف") }
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                Text("قرض و طلب حساب شخصی مدیر", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = onAddManagerGiven, modifier = Modifier.weight(1f)) { Text("قرض پرداختی مدیر") }
                    OutlinedButton(onClick = onAddManagerTaken, modifier = Modifier.weight(1f)) { Text("قرض دریافتی مدیر") }
                }
            }
            items(data.managerLoans, key = { "manager-" + it.id }) { loan ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(loan.name, fontWeight = FontWeight.Bold)
                        Text(if (loan.kind == LoanKind.GIVEN) "طلب شخصی مدیر" else "بدهی شخصی مدیر")
                        Text("اصل: ${LedgerCalculator.formatNumber(loan.amount)} • پرداخت‌شده: ${LedgerCalculator.formatNumber(loan.paid)} • باقی‌مانده: ${LedgerCalculator.formatNumber(loan.remaining)} ${loan.currency}")
                        Row {
                            TextButton(onClick = { onManagerPay(loan) }, enabled = loan.remaining > 0) { Text("ثبت بازپرداخت") }
                            TextButton(onClick = { onManagerDelete(loan) }) { Text("حذف") }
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
private fun ReportsPage(data: LedgerData, onPdf: () -> Unit) {
    val report = LedgerCalculator.periodReport(data, "1200/01/01", "1600/12/31", data.mainCurrency)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("گزارش کلی • ${data.mainCurrency}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Button(onClick = onPdf, modifier = Modifier.fillMaxWidth()) { Text("پیش‌نمایش و ذخیره PDF") }
        SummaryCard("مجموع درآمد", report.incomeTotal)
        SummaryCard("مجموع مصارف", report.expenseTotal)
        SummaryCard("خالص درآمد", report.net)
        SummaryCard("موجودی‌های افتتاحیه", report.openingTotal)
        SummaryCard("تعداد انتقالات", report.transferCount.toLong())
        Text("درآمد به تفکیک دسته", fontWeight = FontWeight.Bold)
        report.incomeByCategory.forEach { (name, value) -> Text("$name: ${LedgerCalculator.formatNumber(value)}") }
        Text("مصارف به تفکیک دسته", fontWeight = FontWeight.Bold)
        report.expenseByCategory.forEach { (name, value) -> Text("$name: ${LedgerCalculator.formatNumber(value)}") }
        Text("برای ذخیره PDF، در پنجره چاپ اندروید گزینه ذخیره به‌صورت PDF را انتخاب کنید.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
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
private fun SettingsPage(data: LedgerData, onExport: () -> Unit, onImport: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("ذخیره‌سازی محلی و آفلاین", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("اطلاعات ثبت‌شده در پایگاه داده Room همین دستگاه ذخیره می‌شود.")
        Text("تعداد معاملات: ${LedgerCalculator.formatNumber(data.transactions.size.toLong())}")
        Text("تعداد قرض و طلب: ${LedgerCalculator.formatNumber(data.loans.size.toLong())}")
        Button(onClick = onExport, modifier = Modifier.fillMaxWidth()) { Text("ذخیره پشتیبان رمزگذاری‌شده") }
        OutlinedButton(onClick = onImport, modifier = Modifier.fillMaxWidth()) { Text("بازیابی پشتیبان رمزگذاری‌شده") }
    }
}

private fun reportHtml(data: LedgerData): String {
    val report = LedgerCalculator.periodReport(data, "1200/01/01", "1600/12/31", data.mainCurrency)
    val rows = data.transactions.sortedByDescending { it.date }.joinToString("") { tx ->
        val title = when (tx.type) { TransactionType.INCOME -> "درآمد"; TransactionType.EXPENSE -> "مصارف"; TransactionType.TRANSFER -> "انتقال"; TransactionType.OPENING -> "ثبت قبلی"; TransactionType.LEGACY_EXCHANGE -> "تبدیل ارز قدیمی" }
        "<tr><td>${htmlEscape(JalaliDate.display(tx.date))}</td><td>${htmlEscape(title)}</td><td>${htmlEscape(tx.category.ifBlank { tx.note })}</td><td>${LedgerCalculator.formatNumber(tx.amount)} ${htmlEscape(tx.currency)}</td></tr>"
    }
    return """<!doctype html><html lang="fa" dir="rtl"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><style>body{font-family:sans-serif;direction:rtl;padding:18px;color:#172033}h1{text-align:center;font-size:20px}table{width:100%;border-collapse:collapse;font-size:12px}th,td{border:1px solid #ccd5e0;padding:7px;text-align:right}th{background:#eaf1ff}.sum{display:flex;justify-content:space-between;margin:8px 0;padding:8px;background:#f2f6fc;border-radius:6px}</style></head><body><h1>گزارش حسابداری آسان</h1><p>ارز گزارش: ${htmlEscape(data.mainCurrency)}</p><div class="sum"><span>مجموع درآمد</span><b>${LedgerCalculator.formatNumber(report.incomeTotal)}</b></div><div class="sum"><span>مجموع مصارف</span><b>${LedgerCalculator.formatNumber(report.expenseTotal)}</b></div><div class="sum"><span>خالص درآمد</span><b>${LedgerCalculator.formatNumber(report.net)}</b></div><table><thead><tr><th>تاریخ</th><th>نوع</th><th>توضیحات</th><th>مبلغ</th></tr></thead><tbody>$rows</tbody></table></body></html>"""
}

private fun htmlEscape(value: String): String = value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
private fun String.toEnglishDigits(): String = map { ch -> when(ch) {
    in '۰'..'۹' -> '0' + (ch - '۰')
    in '٠'..'٩' -> '0' + (ch - '٠')
    else -> ch
} }.joinToString("")
