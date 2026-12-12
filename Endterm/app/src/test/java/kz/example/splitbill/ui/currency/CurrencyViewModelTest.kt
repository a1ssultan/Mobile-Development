package kz.example.splitbill.ui.currency

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kz.example.splitbill.FakeCurrencyApi
import kz.example.splitbill.FakeCurrencyDao
import kz.example.splitbill.data.CurrencyRepository
import kz.example.splitbill.data.remote.ExchangeRatesResponse
import kz.example.splitbill.model.Currency
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

@OptIn(ExperimentalCoroutinesApi::class)
class CurrencyViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val dao = FakeCurrencyDao()
    private var now = 1_000_000L
    private val ok = ExchangeRatesResponse(result = "success", rates = mapOf("USD" to 0.002, "EUR" to 0.0025))

    private fun viewModel(api: FakeCurrencyApi, amount: Long = 0) = CurrencyViewModel(CurrencyRepository(api, dao) { now }, amount)

    /** stateIn(WhileSubscribed) works only while somebody collects the flow, as the screen does. */
    private fun TestScope.observe(vararg flows: StateFlow<*>) = flows.forEach { it.launchIn(backgroundScope) }

    @Before fun setUp() = Dispatchers.setMain(dispatcher) // viewModelScope uses Dispatchers.Main
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun startsWithLoadingThenShowsSuccess() = runTest(dispatcher) {
        val viewModel = viewModel(FakeCurrencyApi(ok))
        observe(viewModel.uiState)
        viewModel.refreshIfNeeded()
        runCurrent()
        assertEquals(CurrencyUiState.Loading, viewModel.uiState.value)

        advanceUntilIdle()
        val state = viewModel.uiState.value as CurrencyUiState.Success
        assertEquals(listOf("USD", "EUR"), state.data.rates.map { it.currency.code })
        assertNull(state.refreshError)
    }

    @Test fun networkFailureWithoutCacheShowsErrorAndRetryRecovers() = runTest(dispatcher) {
        val api = FakeCurrencyApi(IOException("offline"), ok)
        val viewModel = viewModel(api)
        observe(viewModel.uiState)
        viewModel.refreshIfNeeded()
        advanceUntilIdle()
        assertEquals(CurrencyUiState.Error("Нет подключения к интернету."), viewModel.uiState.value)

        viewModel.refresh() // Retry button
        runCurrent() // the request has started but not finished yet
        assertEquals(CurrencyUiState.Loading, viewModel.uiState.value)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value is CurrencyUiState.Success)
        assertEquals(2, api.calls)
    }

    @Test fun networkFailureWithCacheKeepsRatesAndExplains() = runTest(dispatcher) {
        val viewModel = viewModel(FakeCurrencyApi(ok, SocketTimeoutException()))
        observe(viewModel.uiState, viewModel.converter)
        viewModel.refreshIfNeeded()
        advanceUntilIdle()

        viewModel.refresh()
        advanceUntilIdle()
        val state = viewModel.uiState.value as CurrencyUiState.Success
        assertEquals("Сервер не ответил вовремя.", state.refreshError)
        assertEquals(2, state.data.rates.size)

        viewModel.onAmountChange("1000") // the converter still works
        advanceUntilIdle()
        assertNotNull(viewModel.converter.value.result)
    }

    @Test fun apiErrorResultShowsServerMessage() = runTest(dispatcher) {
        val viewModel = viewModel(FakeCurrencyApi(ExchangeRatesResponse(result = "error", errorType = "malformed-request")))
        observe(viewModel.uiState)
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(CurrencyUiState.Error("Сервер вернул ошибку: malformed-request"), viewModel.uiState.value)
    }

    @Test fun refreshReloadsRatesAndDoubleTapSendsOneRequest() = runTest(dispatcher) {
        val newer = ExchangeRatesResponse(result = "success", rates = mapOf("USD" to 0.001))
        val api = FakeCurrencyApi(ok, newer)
        val viewModel = viewModel(api)
        observe(viewModel.uiState)
        viewModel.refreshIfNeeded()
        advanceUntilIdle()

        viewModel.refresh()
        viewModel.refresh()
        runCurrent()
        assertTrue((viewModel.uiState.value as CurrencyUiState.Success).refreshing)
        advanceUntilIdle()
        val state = viewModel.uiState.value as CurrencyUiState.Success
        assertEquals(1000.0, state.data.rates.single().kztPerUnit, 1e-9)
        assertEquals(2, api.calls)
    }

    @Test fun converterUsesAmountFromNavigationSwapAndValidation() = runTest(dispatcher) {
        val viewModel = viewModel(FakeCurrencyApi(ok), amount = 5000)
        observe(viewModel.converter)
        viewModel.refreshIfNeeded()
        advanceUntilIdle()
        assertEquals("5 000,00 KZT = 10,00 USD", viewModel.converter.value.result?.replace(' ', ' '))

        viewModel.swap()
        viewModel.onToChange(Currency("EUR"))
        viewModel.onAmountChange("4")
        advanceUntilIdle()
        assertEquals("4,00 USD = 5,00 EUR", viewModel.converter.value.result)

        viewModel.onAmountChange("4,5,6")
        advanceUntilIdle()
        assertNull(viewModel.converter.value.result)
        assertNotNull(viewModel.converter.value.error)
    }
}
