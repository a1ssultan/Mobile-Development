package kz.example.splitbill.ui.currency

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kz.example.splitbill.model.Currency
import kz.example.splitbill.model.CurrencyRate
import kz.example.splitbill.model.CurrencyRates
import kz.example.splitbill.ui.AppViewModelProvider
import kz.example.splitbill.ui.components.BackButton
import kz.example.splitbill.ui.components.EmptyState
import kz.example.splitbill.ui.components.ErrorState
import kz.example.splitbill.ui.components.LoadingState
import kz.example.splitbill.ui.components.NoticeCard
import kz.example.splitbill.ui.components.SectionHeading
import kz.example.splitbill.ui.theme.SplitBillTheme
import kz.example.splitbill.util.formatFullDate
import kz.example.splitbill.util.plural

/** Stateful wrapper: observes the ViewModel (lifecycle-aware) and passes plain values to [CurrencyRatesContent]. */
@Composable
fun CurrencyRatesScreen(
    onBack: (() -> Unit)?,
    viewModel: CurrencyViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val converter by viewModel.converter.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refreshIfNeeded() }
    CurrencyRatesContent(
        state = state,
        converter = converter,
        onBack = onBack,
        onRefresh = viewModel::refresh,
        onAmountChange = viewModel::onAmountChange,
        onFromChange = viewModel::onFromChange,
        onToChange = viewModel::onToChange,
        onSwap = viewModel::swap
    )
}

/** Stateless UI: draws one of the three states and reports clicks up. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencyRatesContent(
    state: CurrencyUiState,
    converter: ConverterState,
    onBack: (() -> Unit)?,
    onRefresh: () -> Unit,
    onAmountChange: (String) -> Unit = {},
    onFromChange: (Currency) -> Unit = {},
    onToChange: (Currency) -> Unit = {},
    onSwap: () -> Unit = {}
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Валюты", fontWeight = FontWeight.Bold) },
                navigationIcon = { if (onBack != null) BackButton(onBack) },
                actions = {
                    // No second request while one is already running.
                    if (state is CurrencyUiState.Success && state.refreshing) {
                        CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
                    } else IconButton(onClick = onRefresh, enabled = state !is CurrencyUiState.Loading) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Обновить курсы")
                    }
                }
            )
        }
    ) { padding ->
        val modifier = Modifier.fillMaxSize().padding(padding)
        when (state) {
            is CurrencyUiState.Loading -> LoadingState(modifier, "Загружаем курсы валют…")
            is CurrencyUiState.Error -> ErrorState("Курсы не загружены", "${state.message} Сохранённых курсов пока нет.", onRetry = onRefresh, modifier = modifier)
            is CurrencyUiState.Success -> {
                var query by rememberSaveable { mutableStateOf("") }
                val visible = remember(state.data.rates, query) { state.data.rates.filter { it.currency.matches(query) } }
                LazyColumn(
                    modifier = modifier.imePadding(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "status") { StatusCard(state) }
                    item(key = "converter") {
                        ConverterCard(converter, state.data.rates.map { it.currency }, onAmountChange, onFromChange, onToChange, onSwap)
                    }
                    item(key = "heading") { SectionHeading("Курсы к тенге", state.data.rates.size.let { "$it ${plural(it, "валюта", "валюты", "валют")}" }) }
                    item(key = "search") { SearchField(query, onChange = { query = it }) }
                    if (visible.isEmpty()) item(key = "empty") { EmptyState(Icons.Filled.SearchOff, "Ничего не найдено", "Попробуйте код (USD) или название валюты.") }
                    // Stable keys: the currency code is unique.
                    items(visible, key = { it.currency.code }) { RateRow(it) }
                }
            }
        }
    }
}

private fun Currency.matches(query: String) = code.contains(query.trim(), ignoreCase = true) || name.contains(query.trim(), ignoreCase = true)

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) = OutlinedTextField(
    value = query,
    onValueChange = onChange,
    placeholder = { Text("Поиск валюты") },
    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
    singleLine = true,
    modifier = Modifier.fillMaxWidth()
)

/** Tells honestly how old the data is and whether the last refresh worked. */
@Composable
private fun StatusCard(state: CurrencyUiState.Success) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            state.refreshError != null -> NoticeCard(Icons.Filled.CloudOff, "${state.refreshError} Показаны сохранённые курсы, конвертер работает по ним.")
            state.outdated && !state.refreshing -> NoticeCard(Icons.Filled.Schedule, "Курсы устарели. Обновите их, когда появится интернет.")
        }
        Text(
            listOfNotNull(
                state.data.updatedAt?.let { "Курсы от ${formatFullDate(it)}" },
                "Загружены ${formatFullDate(state.data.fetchedAt)}"
            ).joinToString("\n"),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ConverterCard(
    state: ConverterState, currencies: List<Currency>,
    onAmountChange: (String) -> Unit, onFromChange: (Currency) -> Unit, onToChange: (Currency) -> Unit, onSwap: () -> Unit
) {
    val options = remember(currencies) { listOf(Currency.KZT) + currencies }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Конвертер", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = state.amount,
                onValueChange = onAmountChange,
                label = { Text("Сумма, ${state.from.code}") },
                singleLine = true,
                isError = state.error != null,
                supportingText = state.error?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                CurrencyPicker("Из", state.from, options, onFromChange, Modifier.weight(1f))
                IconButton(onClick = onSwap) { Icon(Icons.Filled.SwapHoriz, contentDescription = "Поменять местами") }
                CurrencyPicker("В", state.to, options, onToChange, Modifier.weight(1f))
            }
            Text(
                state.result ?: "Введите сумму, чтобы увидеть результат",
                style = if (state.result != null) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyMedium,
                fontWeight = if (state.result != null) FontWeight.Bold else null
            )
        }
    }
}

/** A button that opens a dialog with search: the list of about 160 currencies is too long for a drop-down menu. */
@Composable
private fun CurrencyPicker(label: String, selected: Currency, options: List<Currency>, onSelect: (Currency) -> Unit, modifier: Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = modifier) {
        Text("$label: ${selected.flag} ${selected.code}", maxLines = 1)
        Icon(Icons.Filled.ArrowDropDown, contentDescription = "Выбрать валюту")
    }
    if (open) {
        var query by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Выберите валюту") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SearchField(query, onChange = { query = it })
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        items(options.filter { it.matches(query) }, key = { it.code }) { currency ->
                            Text(
                                "${currency.flag}  ${currency.code} · ${currency.name}",
                                fontWeight = if (currency == selected) FontWeight.Bold else null,
                                modifier = Modifier.fillMaxWidth().clickable { onSelect(currency); open = false }.padding(vertical = 12.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Закрыть") } }
        )
    }
}

@Composable
private fun RateRow(rate: CurrencyRate) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(rate.currency.flag, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(rate.displayText(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(rate.currency.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ---- Previews: each state can be checked in Android Studio without network ----

private val previewRates = CurrencyRates(
    rates = listOf("USD", "EUR", "GBP").mapIndexed { i, code -> CurrencyRate(Currency(code), 450.0 + i * 50) },
    updatedAt = 1_796_083_351_000, fetchedAt = 1_796_083_351_000, expiresAt = 1_796_169_751_000
)

@Preview(showBackground = true)
@Composable
private fun OfflinePreview() = SplitBillTheme {
    CurrencyRatesContent(CurrencyUiState.Success(previewRates, refreshError = "Нет подключения к интернету."), ConverterState(), {}, {})
}

@Preview(showBackground = true)
@Composable
private fun LoadingPreview() = SplitBillTheme { CurrencyRatesContent(CurrencyUiState.Loading, ConverterState(), {}, {}) }

@Preview(showBackground = true)
@Composable
private fun ErrorPreview() = SplitBillTheme {
    CurrencyRatesContent(CurrencyUiState.Error("Нет подключения к интернету."), ConverterState(), {}, {})
}
