package kz.example.splitbill.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kz.example.splitbill.model.AuthState
import kz.example.splitbill.ui.components.BackButton

/**
 * Navigation-level guard. For a guest the protected [content] is not composed at all, so its ViewModel
 * is not even created, no matter how the destination was opened (tab, button or notification).
 * The second level of protection is in SplitBillRepository.
 */
@Composable
fun RequireAccount(authState: AuthState, title: String, onLogin: () -> Unit, onRegister: () -> Unit, onBack: (() -> Unit)?, content: @Composable () -> Unit) {
    if (authState is AuthState.Authenticated) content()
    else AccountRequiredScreen(title, onLogin, onRegister, onBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountRequiredScreen(title: String, onLogin: () -> Unit, onRegister: () -> Unit, onBack: (() -> Unit)?) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(title, fontWeight = FontWeight.Bold) }, navigationIcon = { if (onBack != null) BackButton(onBack) }) }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
            Text("Нужен аккаунт", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "Вы пользуетесь приложением как гость. Быстрый расчёт и курсы валют доступны без входа, а с аккаунтом можно:",
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
            )
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(
                        "сохранять счета с позициями и участниками",
                        "вести список друзей и общий баланс",
                        "отмечать возвраты долгов",
                        "восстанавливать счета из корзины",
                        "получать напоминания о долгах"
                    ).forEach {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                            Text(it)
                        }
                    }
                }
            }
            Button(onClick = onLogin, modifier = Modifier.fillMaxWidth()) { Text("Войти") }
            OutlinedButton(onClick = onRegister, modifier = Modifier.fillMaxWidth()) { Text("Создать аккаунт") }
        }
    }
}
