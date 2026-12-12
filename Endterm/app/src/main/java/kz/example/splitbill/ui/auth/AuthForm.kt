package kz.example.splitbill.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kz.example.splitbill.ui.components.BackButton

/** Common layout of the sign-in and registration screens. [fields] differ; everything else is the same. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthForm(
    title: String,
    hint: String,
    submitText: String,
    switchText: String,
    state: AuthUiState,
    onBack: () -> Unit,
    onSubmit: () -> Unit,
    onSwitch: () -> Unit,
    fields: @Composable ColumnScope.() -> Unit
) {
    val focus = LocalFocusManager.current
    Scaffold(topBar = { TopAppBar(title = { Text(title) }, navigationIcon = { BackButton(onBack) }) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant)
            fields()
            state.failure?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = { focus.clearFocus(); onSubmit() }, enabled = !state.submitting, modifier = Modifier.fillMaxWidth()) {
                if (state.submitting) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text(submitText)
            }
            TextButton(onClick = onSwitch, enabled = !state.submitting, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(switchText) }
        }
    }
}

/** A text field with its own validation error. Password fields get a show/hide button. */
@Composable
fun AuthTextField(
    field: AuthField,
    label: String,
    state: AuthUiState,
    onChange: (AuthField, String) -> Unit,
    autofill: ContentType,
    help: String? = null,
    /** Set for the last field of the form: the keyboard button submits it. */
    onDone: (() -> Unit)? = null
) {
    val isPassword = field == AuthField.PASSWORD || field == AuthField.CONFIRMATION
    var visible by rememberSaveable { mutableStateOf(false) }
    val error = state.errors[field]
    OutlinedTextField(
        value = state[field],
        onValueChange = { onChange(field, it.take(100)) },
        label = { Text(label) },
        singleLine = true,
        enabled = !state.submitting,
        isError = error != null,
        supportingText = (error ?: help)?.let { { Text(it) } },
        visualTransformation = if (isPassword && !visible) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = if (isPassword) {
            {
                IconButton(onClick = { visible = !visible }) {
                    Icon(
                        if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (visible) "Скрыть пароль" else "Показать пароль"
                    )
                }
            }
        } else null,
        keyboardOptions = KeyboardOptions(
            capitalization = if (field == AuthField.NAME) KeyboardCapitalization.Words else KeyboardCapitalization.None,
            autoCorrectEnabled = field == AuthField.NAME,
            keyboardType = when {
                isPassword -> KeyboardType.Password
                field == AuthField.EMAIL -> KeyboardType.Email
                else -> KeyboardType.Text
            },
            imeAction = if (onDone != null) ImeAction.Done else ImeAction.Next
        ),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        modifier = Modifier.fillMaxWidth().semantics { contentType = autofill }
    )
}
