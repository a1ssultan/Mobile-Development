package kz.example.splitbill.ui.currency

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kz.example.splitbill.data.CurrencyRepository
import kz.example.splitbill.model.CurrencyRate
import kz.example.splitbill.model.CurrencyRates
import kz.example.splitbill.ui.AppViewModelProvider
import kz.example.splitbill.ui.components.BackButton
import kz.example.splitbill.ui.theme.SplitBillTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Stateful wrapper: observes the ViewModel (lifecycle-aware) and passes plain values to [CurrencyRatesContent]. */
@Composable
fun CurrencyRatesScreen(
    onBack: () -> Unit,
    viewModel: CurrencyViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    CurrencyRatesContent(state = state, onBack = onBack, onRefresh = viewModel::loadRates)
}

/** Stateless UI: draws one of the three states and reports clicks up. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencyRatesContent(state: CurrencyUiState, onBack: () -> Unit, onRefresh: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Currency Rates", fontWeight = FontWeight.Bold) },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    // Refresh is disabled while a request is already running.
                    IconButton(onClick = onRefresh, enabled = state !is CurrencyUiState.Loading) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh rates")
                    }
                }
            )
        }
    ) { padding ->
        val modifier = Modifier.fillMaxSize().padding(padding)
        when (state) {
            is CurrencyUiState.Loading -> LoadingState(modifier)
            is CurrencyUiState.Error -> ErrorState(state.message, onRetry = onRefresh, modifier = modifier)
            is CurrencyUiState.Success -> RatesList(state.data, modifier)
        }
    }
}

@Composable
private fun LoadingState(modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text("Loading exchange rates…", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ErrorState(message: String, onRetry: () -> Unit, modifier: Modifier) {
    Column(
        modifier.padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Filled.CloudOff, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.error)
        Text("Could not load rates", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Button(onClick = onRetry) {
            Icon(Icons.Filled.Refresh, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Retry")
        }
    }
}

@Composable
private fun RatesList(data: CurrencyRates, modifier: Modifier) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { HeaderCard(data.updatedAtMillis) }
        // Stable keys: the currency code is unique.
        items(data.rates, key = { it.currency.code }) { RateRow(it) }
    }
}

@Composable
private fun HeaderCard(updatedAtMillis: Long?) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Rates in Kazakhstani tenge (KZT)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("How many tenge one unit of each currency costs.", style = MaterialTheme.typography.bodyMedium)
            if (updatedAtMillis != null) {
                Text(
                    "Updated: ${SimpleDateFormat("d MMM yyyy, HH:mm", Locale.US).format(Date(updatedAtMillis))}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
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
    rates = CurrencyRepository.POPULAR_CURRENCIES.take(3).mapIndexed { i, c -> CurrencyRate(c, 450.0 + i * 50) },
    updatedAtMillis = 1_796_083_351_000
)

@Preview(showBackground = true)
@Composable
private fun SuccessPreview() = SplitBillTheme { CurrencyRatesContent(CurrencyUiState.Success(previewRates), {}, {}) }

@Preview(showBackground = true)
@Composable
private fun LoadingPreview() = SplitBillTheme { CurrencyRatesContent(CurrencyUiState.Loading, {}, {}) }

@Preview(showBackground = true)
@Composable
private fun ErrorPreview() = SplitBillTheme {
    CurrencyRatesContent(CurrencyUiState.Error("No internet connection. Check your network and try again."), {}, {})
}
