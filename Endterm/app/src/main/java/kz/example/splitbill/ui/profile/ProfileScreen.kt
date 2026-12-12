package kz.example.splitbill.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kz.example.splitbill.model.Friend
import kz.example.splitbill.model.UserProfile
import kz.example.splitbill.ui.AppViewModelProvider
import kz.example.splitbill.ui.components.Avatar
import kz.example.splitbill.ui.components.ConfirmDialog
import kz.example.splitbill.ui.components.ErrorState
import kz.example.splitbill.ui.components.LoadingState
import kz.example.splitbill.ui.components.NoticeCard
import kz.example.splitbill.ui.components.rememberNotificationAccess
import kz.example.splitbill.util.formatFullDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(viewModel: ProfileViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val editor by viewModel.editor.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.refresh() } // the remote profile is requested every time the screen is opened
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.messageShown()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Профиль", fontWeight = FontWeight.Bold) },
                actions = {
                    val refreshing = (state as? ProfileUiState.Ready)?.refreshing == true
                    if (refreshing) CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
                    else IconButton(onClick = viewModel::refresh) { Icon(Icons.Filled.Refresh, contentDescription = "Обновить профиль") }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (val current = state) {
                ProfileUiState.Loading -> LoadingState(Modifier.padding(32.dp), "Загружаем профиль…")
                is ProfileUiState.Error -> ErrorState("Профиль не загружен", current.message, onRetry = viewModel::refresh)
                is ProfileUiState.Ready -> {
                    if (current.warning != null) NoticeCard(Icons.Filled.CloudOff, "${current.warning} Показана сохранённая копия.")
                    ProfileCard(current.profile, onEdit = viewModel::startEditing)
                }
            }
            // Signing out and reminders do not depend on the remote profile.
            RemindersCard(viewModel)
            OutlinedButton(
                onClick = { confirmSignOut = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                Text("Выйти из аккаунта")
            }
        }
    }

    editor?.let { NameDialog(it, viewModel::onNameChange, viewModel::saveName, viewModel::cancelEditing) }
    if (confirmSignOut) ConfirmDialog(
        title = "Выйти из аккаунта?",
        text = "Счета останутся на этом устройстве и будут видны только после входа в этот же аккаунт.",
        confirm = "Выйти",
        icon = Icons.AutoMirrored.Filled.Logout,
        onConfirm = { confirmSignOut = false; viewModel.signOut() },
        onDismiss = { confirmSignOut = false }
    )
}

@Composable
private fun ProfileCard(profile: UserProfile, onEdit: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Avatar(Friend(id = 1, name = profile.displayName), size = 56.dp)
                Column(Modifier.weight(1f)) {
                    Text(profile.displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(profile.email, style = MaterialTheme.typography.bodyMedium)
                }
                IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Изменить имя") }
            }
            profile.createdAt?.let { LabeledText("Аккаунт создан", formatFullDate(it)) }
            SelectionContainer { LabeledText("ID пользователя", profile.uid) }
            LabeledText("Получено с сервера", formatFullDate(profile.syncedAt))
        }
    }
}

@Composable
private fun LabeledText(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun RemindersCard(viewModel: ProfileViewModel) {
    val settings by viewModel.reminders.collectAsStateWithLifecycle()
    val checking by viewModel.checkingDebts.collectAsStateWithLifecycle()
    val notifications = rememberNotificationAccess()

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Напоминания о долгах", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Примерно раз в день, если кто-то не вернул деньги вам или вы кому-то.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.enabled,
                    onCheckedChange = { enabled ->
                        viewModel.setReminders(enabled)
                        if (enabled && !notifications.granted) notifications.request()
                    },
                    modifier = Modifier.semantics { contentDescription = "Напоминания о долгах" }
                )
            }
            if (settings.enabled) {
                if (!notifications.granted) NoticeCard(
                    Icons.Filled.NotificationsOff, "Уведомления запрещены, напоминания не придут.",
                    action = "Разрешить", onAction = notifications.request
                )
                OutlinedButton(onClick = viewModel::checkDebtsNow, enabled = !checking, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text(if (checking) "Проверяем…" else "Проверить долги сейчас")
                }
            }
        }
    }
}

@Composable
private fun NameDialog(editor: NameEditor, onChange: (String) -> Unit, onSave: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = { if (!editor.saving) onDismiss() },
        title = { Text("Изменить имя") },
        text = {
            OutlinedTextField(
                value = editor.name,
                onValueChange = onChange,
                label = { Text("Имя") },
                singleLine = true,
                enabled = !editor.saving,
                isError = editor.error != null,
                supportingText = editor.error?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
            )
        },
        confirmButton = {
            Button(onClick = onSave, enabled = !editor.saving) {
                if (editor.saving) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text("Сохранить")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !editor.saving) { Text("Отмена") } }
    )
}
