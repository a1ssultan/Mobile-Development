package kz.example.splitbill.ui.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.autofill.ContentType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kz.example.splitbill.model.AuthValidator
import kz.example.splitbill.ui.AppViewModelProvider

@Composable
fun RegisterScreen(onBack: () -> Unit, onLogin: () -> Unit, viewModel: AuthViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AuthForm(
        title = "Регистрация",
        hint = "Аккаунт нужен, чтобы сохранять счета и следить за долгами.",
        submitText = "Создать аккаунт",
        switchText = "Уже есть аккаунт? Войти",
        state = state, onBack = onBack, onSubmit = viewModel::register, onSwitch = onLogin
    ) {
        AuthTextField(AuthField.NAME, "Имя", state, viewModel::onChange, ContentType.PersonFullName)
        AuthTextField(AuthField.EMAIL, "Email", state, viewModel::onChange, ContentType.EmailAddress)
        AuthTextField(
            AuthField.PASSWORD, "Пароль", state, viewModel::onChange, ContentType.NewPassword,
            help = "Минимум ${AuthValidator.MIN_PASSWORD} символов, буквы и цифры"
        )
        AuthTextField(AuthField.CONFIRMATION, "Повторите пароль", state, viewModel::onChange, ContentType.NewPassword, onDone = viewModel::register)
    }
}
