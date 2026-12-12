package kz.example.splitbill.ui.currency

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kz.example.splitbill.data.CurrencyApiException
import kz.example.splitbill.data.CurrencyRepository
import kz.example.splitbill.model.Currency
import kz.example.splitbill.model.CurrencyConverter
import kz.example.splitbill.model.CurrencyRate
import kz.example.splitbill.model.CurrencyRates
import kz.example.splitbill.util.formatAmount
import retrofit2.HttpException
import java.io.IOException
import java.io.InterruptedIOException

/** The screen is always in exactly one of these three states. */
sealed interface CurrencyUiState {
    data object Loading : CurrencyUiState

    /** Nothing is cached and the request failed. */
    data class Error(val message: String) : CurrencyUiState

    /**
     * Rates from Room. [refreshing] - a request is running; [outdated] - the provider already has newer rates;
     * [refreshError] - the last request failed, so cached rates are shown.
     */
    data class Success(
        val data: CurrencyRates,
        val refreshing: Boolean = false,
        val outdated: Boolean = false,
        val refreshError: String? = null
    ) : CurrencyUiState
}

data class ConverterState(
    val amount: String = "",
    val from: Currency = Currency.KZT,
    val to: Currency = Currency("USD"),
    /** "10 000,00 KZT = 21,40 USD" */
    val result: String? = null,
    val error: String? = null
)

class CurrencyViewModel(private val repository: CurrencyRepository, initialAmountKzt: Long = 0) : ViewModel() {

    private data class Request(val running: Boolean = false, val error: String? = null)
    private val request = MutableStateFlow(Request())

    /** Data always comes from Room; the network request only adds "running" or "failed" to it. */
    val uiState: StateFlow<CurrencyUiState> = combine(repository.rates, request) { rates, request ->
        when {
            rates != null -> CurrencyUiState.Success(rates, request.running, rates.isOutdated(repository.now()), request.error)
            request.error != null -> CurrencyUiState.Error(request.error)
            else -> CurrencyUiState.Loading
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CurrencyUiState.Loading)

    private val input = MutableStateFlow(ConverterState(amount = if (initialAmountKzt > 0) "$initialAmountKzt" else ""))

    val converter: StateFlow<ConverterState> = combine(input, repository.rates) { input, rates -> calculate(input, rates) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), input.value)

    // ---- Rates ----

    /** Called every time the screen is opened: no request is sent while the cache is fresh. */
    fun refreshIfNeeded() = load { repository.refreshIfNeeded() }

    /** Refresh and Retry buttons. */
    fun refresh() = load { repository.refresh() }

    private fun load(action: suspend () -> Unit) {
        if (request.value.running) return
        request.value = Request(running = true)
        viewModelScope.launch {
            val error = try {
                action()
                null
            } catch (e: CancellationException) {
                throw e // the screen was closed: not an error to show
            } catch (e: Exception) {
                errorMessage(e)
            }
            request.value = Request(error = error)
        }
    }

    private fun errorMessage(e: Exception): String = when (e) {
        is InterruptedIOException -> "Сервер не ответил вовремя." // timeouts, including SocketTimeoutException
        is IOException -> "Нет подключения к интернету."
        is HttpException -> "Сервер сейчас недоступен (HTTP ${e.code()})."
        is SerializationException -> "Сервер прислал непонятный ответ."
        is CurrencyApiException -> e.message ?: "Сервер вернул ошибку."
        else -> "Не удалось загрузить курсы."
    }

    // ---- Converter ----

    fun onAmountChange(value: String) = input.update { it.copy(amount = value.take(15)) }
    fun onFromChange(currency: Currency) = input.update { it.copy(from = currency) }
    fun onToChange(currency: Currency) = input.update { it.copy(to = currency) }
    fun swap() = input.update { it.copy(from = it.to, to = it.from) }

    private fun calculate(input: ConverterState, rates: CurrencyRates?): ConverterState = when (val parsed = CurrencyConverter.parse(input.amount)) {
        CurrencyConverter.Input.Empty -> input
        is CurrencyConverter.Input.Invalid -> input.copy(error = parsed.message)
        is CurrencyConverter.Input.Valid -> {
            val from = rates?.find(input.from)
            val to = rates?.find(input.to)
            if (from == null || to == null) input.copy(error = "Нет курса для этой пары валют".takeIf { rates != null })
            else {
                val result = CurrencyConverter.convert(parsed.amount, from, to)
                input.copy(result = "${formatAmount(parsed.amount)} ${from.currency.code} = ${formatAmount(result)} ${to.currency.code}")
            }
        }
    }

    private fun CurrencyRates.find(currency: Currency): CurrencyRate? =
        if (currency == Currency.KZT) CurrencyRate(Currency.KZT, 1.0) else rates.firstOrNull { it.currency == currency }
}
