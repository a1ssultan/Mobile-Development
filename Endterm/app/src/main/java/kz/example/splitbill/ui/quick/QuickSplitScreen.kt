package kz.example.splitbill.ui.quick

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kz.example.splitbill.ui.AppViewModelProvider
import kz.example.splitbill.ui.components.BackButton
import kz.example.splitbill.ui.components.MoneyRow
import kz.example.splitbill.ui.components.SectionHeading
import kz.example.splitbill.ui.components.ServicePercentSelector
import kz.example.splitbill.ui.components.shareText

/** [onBack] is null when the screen is a tab (guest). [onSave] is null when there is nothing to offer (signed-in user). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickSplitScreen(
    onBack: (() -> Unit)?,
    onSave: (() -> Unit)?,
    onConvert: (amountKzt: Long) -> Unit,
    viewModel: QuickSplitViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Быстрый расчёт", fontWeight = FontWeight.Bold) },
                navigationIcon = { if (onBack != null) BackButton(onBack) },
                actions = { IconButton(onClick = viewModel::clear) { Icon(Icons.Filled.RestartAlt, contentDescription = "Очистить расчёт") } }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    "Разделите один счёт прямо сейчас. Расчёт не сохраняется.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item {
                OutlinedTextField(
                    value = form.common,
                    onValueChange = viewModel::onCommonChange,
                    label = { Text("Общая сумма на всех, ₸") },
                    supportingText = { Text("Делится поровну") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeading("Сервисный сбор")
                    ServicePercentSelector(form.servicePercent, viewModel::onServiceChange)
                }
            }
            item { SectionHeading("Участники", "${form.people.size} чел.") }
            items(form.people, key = { "person-${it.id}" }) { person ->
                PersonRow(
                    person,
                    onName = { viewModel.onNameChange(person.id, it) },
                    onOwn = { viewModel.onOwnChange(person.id, it) },
                    onRemove = { viewModel.removePerson(person.id) }.takeIf { form.people.size > QuickSplitViewModel.MIN_PEOPLE }
                )
            }
            item {
                TextButton(onClick = viewModel::addPerson, enabled = form.people.size < QuickSplitViewModel.MAX_PEOPLE) {
                    Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text("Добавить участника")
                }
            }
            item {
                if (form.shares.isEmpty()) {
                    Text("Введите общую сумму или личные заказы, чтобы увидеть результат.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else ResultCard(
                    form,
                    onShare = { context.shareText(form.shareText()) },
                    onConvert = { onConvert(form.total) },
                    onSave = onSave
                )
            }
        }
    }
}

@Composable
private fun PersonRow(person: QuickPerson, onName: (String) -> Unit, onOwn: (String) -> Unit, onRemove: (() -> Unit)?) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = person.name,
            onValueChange = onName,
            label = { Text("Участник ${person.id}") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            modifier = Modifier.weight(1.2f)
        )
        OutlinedTextField(
            value = person.own,
            onValueChange = onOwn,
            label = { Text("Лично, ₸") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            modifier = Modifier.weight(1f)
        )
        if (onRemove != null) IconButton(onClick = onRemove) { Icon(Icons.Filled.Close, contentDescription = "Убрать: ${person.displayName}") }
    }
}

@Composable
private fun ResultCard(form: QuickSplit, onShare: () -> Unit, onConvert: () -> Unit, onSave: (() -> Unit)?) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MoneyRow("Итого с сервисом", form.total, bold = true)
            HorizontalDivider()
            form.shares.forEach { MoneyRow(it.person.name, it.total) }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text("Отправить")
                }
                OutlinedButton(onClick = onConvert, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.CurrencyExchange, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text("В валюту")
                }
            }
            if (onSave != null) Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                Text("Сохранять счета и долги")
            }
        }
    }
}
