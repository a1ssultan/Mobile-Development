package kz.example.splitbill.ui.currency

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kz.example.splitbill.data.CurrencyRepository
import kz.example.splitbill.data.remote.CurrencyApi
import kz.example.splitbill.data.remote.ExchangeRatesResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class CurrencyViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    /** Each call waits 1 s of virtual time (like a real request), then returns the next answer: a response, or an exception to throw. */
    private class FakeApi(vararg answers: Any) : CurrencyApi {
        private val queue = ArrayDeque(answers.toList())
        var calls = 0
        override suspend fun getLatestRates(base: String): ExchangeRatesResponse {
            calls++
            delay(1_000)
            val next = queue.removeFirst()
            if (next is Exception) throw next
            return next as ExchangeRatesResponse
        }
    }

    private val ok = ExchangeRatesResponse(result = "success", rates = mapOf("USD" to 0.002, "EUR" to 0.0025))

    @Before fun setUp() = Dispatchers.setMain(dispatcher) // viewModelScope uses Dispatchers.Main
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun startsWithLoadingThenShowsSuccess() = runTest(dispatcher) {
        val viewModel = CurrencyViewModel(CurrencyRepository(FakeApi(ok)))
        assertEquals(CurrencyUiState.Loading, viewModel.uiState.value)

        advanceUntilIdle()
        val state = viewModel.uiState.value as CurrencyUiState.Success
        assertEquals(listOf("USD", "EUR"), state.data.rates.map { it.currency.code })
    }

    @Test fun networkFailureShowsErrorAndRetryRecovers() = runTest(dispatcher) {
        val api = FakeApi(IOException("timeout"), ok)
        val viewModel = CurrencyViewModel(CurrencyRepository(api))
        advanceUntilIdle()
        val error = viewModel.uiState.value as CurrencyUiState.Error
        assertTrue(error.message.startsWith("No internet connection"))

        viewModel.loadRates() // Retry button
        runCurrent() // the request has started but not finished yet
        assertEquals(CurrencyUiState.Loading, viewModel.uiState.value)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value is CurrencyUiState.Success)
        assertEquals(2, api.calls)
    }

    @Test fun apiErrorResultShowsServerMessage() = runTest(dispatcher) {
        val viewModel = CurrencyViewModel(CurrencyRepository(FakeApi(ExchangeRatesResponse(result = "error", errorType = "malformed-request"))))
        advanceUntilIdle()
        assertEquals(CurrencyUiState.Error("The server returned an error: malformed-request"), viewModel.uiState.value)
    }

    @Test fun refreshReloadsRates() = runTest(dispatcher) {
        val newer = ExchangeRatesResponse(result = "success", rates = mapOf("USD" to 0.001))
        val api = FakeApi(ok, newer)
        val viewModel = CurrencyViewModel(CurrencyRepository(api))
        advanceUntilIdle()

        viewModel.loadRates() // Refresh button
        advanceUntilIdle()
        val state = viewModel.uiState.value as CurrencyUiState.Success
        assertEquals(1000.0, state.data.rates.single().kztPerUnit, 1e-9)
        assertEquals(2, api.calls)
    }
}
