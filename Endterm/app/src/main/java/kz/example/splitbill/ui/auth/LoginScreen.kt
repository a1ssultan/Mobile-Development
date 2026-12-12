package kz.example.splitbill.ui.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.autofill.ContentType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kz.example.splitbill.ui.AppViewModelProvider

@Composable
fun LoginScreen(onBack: () -> Unit, onRegister: () -> Unit, viewModel: AuthViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AuthForm(
        title = "Вход",
        hint = "Войдите, чтобы открыть свои счета, друзей и долги.",
        submitText = "Войти",
        switchText = "Нет аккаунта? Зарегистрироваться",
        state = state, onBack = onBack, onSubmit = viewModel::signIn, onSwitch = onRegister
    ) {
        AuthTextField(AuthField.EMAIL, "Email", state, viewModel::onChange, ContentType.EmailAddress)
        AuthTextField(AuthField.PASSWORD, "Пароль", state, viewModel::onChange, ContentType.Password, onDone = viewModel::signIn)
    }
}
