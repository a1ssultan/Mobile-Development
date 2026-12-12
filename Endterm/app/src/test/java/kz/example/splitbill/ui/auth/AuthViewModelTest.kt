package kz.example.splitbill.ui.auth

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kz.example.splitbill.FakeAuthRepository
import kz.example.splitbill.data.AuthException
import kz.example.splitbill.data.remote.firebase.authErrorMessage
import kz.example.splitbill.model.AuthState
import kz.example.splitbill.model.user
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val auth = FakeAuthRepository()
    private val viewModel by lazy { AuthViewModel(auth) }

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun fill(name: String = "Ali", email: String = "ali@mail.kz", password: String = "secret123", repeated: String = password) {
        viewModel.onChange(AuthField.NAME, name)
        viewModel.onChange(AuthField.EMAIL, email)
        viewModel.onChange(AuthField.PASSWORD, password)
        viewModel.onChange(AuthField.CONFIRMATION, repeated)
    }

    @Test fun invalidFormIsNotSent() = runTest(dispatcher) {
        fill(name = "", email = "wrong", password = "123", repeated = "1234")
        viewModel.register()
        advanceUntilIdle()
        assertEquals(AuthField.entries.toSet(), viewModel.uiState.value.errors.keys)
        assertTrue(auth.requests.isEmpty())

        viewModel.onChange(AuthField.EMAIL, "a") // typing clears the error of this field only
        assertFalse(AuthField.EMAIL in viewModel.uiState.value.errors)
        assertTrue(AuthField.NAME in viewModel.uiState.value.errors)
    }

    @Test fun registrationSignsInAndDoubleTapSendsOneRequest() = runTest(dispatcher) {
        fill(name = " Ali ", email = " ali@mail.kz ")
        viewModel.register()
        viewModel.register()
        runCurrent()
        assertTrue(viewModel.uiState.value.submitting)
        advanceUntilIdle()
        assertEquals(listOf("register Ali ali@mail.kz"), auth.requests)
        assertEquals("Ali", auth.authState.value.user?.displayName)
        assertFalse(viewModel.uiState.value.submitting)
    }

    @Test fun failedSignInShowsMessageAndCanBeRepeated() = runTest(dispatcher) {
        fill()
        auth.failure = AuthException("Неверный email или пароль")
        viewModel.signIn()
        advanceUntilIdle()
        assertEquals("Неверный email или пароль", viewModel.uiState.value.failure)
        assertEquals(AuthState.Guest, auth.authState.value)

        auth.failure = null
        viewModel.signIn()
        advanceUntilIdle()
        assertTrue(auth.authState.value is AuthState.Authenticated)
    }

    @Test fun firebaseCodesDoNotRevealWhichFieldIsWrong() {
        assertEquals(authErrorMessage("ERROR_USER_NOT_FOUND"), authErrorMessage("ERROR_WRONG_PASSWORD"))
        assertTrue("уже есть" in authErrorMessage("ERROR_EMAIL_ALREADY_IN_USE"))
        assertTrue("Authentication" in authErrorMessage("CONFIGURATION_NOT_FOUND"))
    }
}
