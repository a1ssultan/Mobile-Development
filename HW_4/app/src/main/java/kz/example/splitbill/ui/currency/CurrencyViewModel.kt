package kz.example.splitbill.ui.currency

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kz.example.splitbill.data.CurrencyApiException
import kz.example.splitbill.data.CurrencyRepository
import kz.example.splitbill.model.CurrencyRates
import retrofit2.HttpException
import java.io.IOException

/** The screen is always in exactly one of these three states. */
sealed interface CurrencyUiState {
    data object Loading : CurrencyUiState
    data class Success(val data: CurrencyRates) : CurrencyUiState
    data class Error(val message: String) : CurrencyUiState
}

/**
 * Loads the rates once when the screen opens, and again on Retry / Refresh.
 * The request runs in viewModelScope, so it is cancelled automatically when the screen is closed.
 */
class CurrencyViewModel(private val repository: CurrencyRepository) : ViewModel() {

    private val _uiState = MutableStateFlow<CurrencyUiState>(CurrencyUiState.Loading)
    val uiState: StateFlow<CurrencyUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        loadRates()
    }

    /** Used for the first load, the Retry button and the Refresh button. */
    fun loadRates() {
        loadJob?.cancel() // if the user taps Refresh twice, only the latest request matters
        loadJob = viewModelScope.launch {
            _uiState.value = CurrencyUiState.Loading
            _uiState.value = try {
                CurrencyUiState.Success(repository.getRates())
            } catch (e: CancellationException) {
                throw e // the coroutine was cancelled on purpose: not an error to show
            } catch (e: Exception) {
                CurrencyUiState.Error(errorMessage(e))
            }
        }
    }

    private fun errorMessage(e: Exception): String = when (e) {
        is IOException -> "No internet connection. Check your network and try again."
        is HttpException -> "The server is not available right now (HTTP ${e.code()}). Please try again later."
        is CurrencyApiException -> e.message ?: "The server returned an error."
        else -> "Could not load exchange rates. Please try again."
    }
}
