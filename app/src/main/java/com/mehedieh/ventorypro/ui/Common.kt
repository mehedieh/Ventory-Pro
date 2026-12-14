package com.mehedieh.ventorypro.ui

import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mehedieh.ventorypro.backup.BackupException
import com.mehedieh.ventorypro.backup.DriveException
import com.mehedieh.ventorypro.data.repo.VentoryException
import com.mehedieh.ventorypro.ui.components.FieldLabel
import com.mehedieh.ventorypro.ui.components.FieldShape
import com.mehedieh.ventorypro.ui.components.date
import com.mehedieh.ventorypro.ui.theme.V
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset

val LocalSnackbar = staticCompositionLocalOf { SnackbarHostState() }

/** ViewModel base that turns business exceptions into snackbar messages. */
abstract class BaseViewModel : ViewModel() {
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    protected fun message(text: String) { _messages.tryEmit(text) }

    protected fun launchSafe(onError: (String) -> Unit = {}, block: suspend CoroutineScope.() -> Unit) =
        viewModelScope.launch {
            try {
                block()
            } catch (e: VentoryException) {
                message(e.message ?: "Something went wrong"); onError(e.message ?: "")
            } catch (e: BackupException) {
                message(e.message ?: "Backup error"); onError(e.message ?: "")
            } catch (e: DriveException) {
                message(e.message ?: "Google Drive error"); onError(e.message ?: "")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: android.database.sqlite.SQLiteConstraintException) {
                message("That value is already in use. Please use a different one."); onError("")
            } catch (e: Exception) {
                message("Unexpected error: ${e.message ?: e.javaClass.simpleName}"); onError("")
            }
        }
}

@Composable
fun CollectMessages(flow: Flow<String>) {
    val host = LocalSnackbar.current
    LaunchedEffect(flow) { flow.collect { host.showSnackbar(it) } }
}

/** Convert a date-picker UTC midnight to a local timestamp on that day at the current time. */
fun pickerToLocal(utcMillis: Long): Long {
    val d = Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()
    return d.atTime(LocalTime.now()).atZone(com.mehedieh.ventorypro.core.Dates.zone).toInstant().toEpochMilli()
}

fun localToPicker(local: Long): Long =
    com.mehedieh.ventorypro.core.Dates.toLocalDate(local).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, millis: Long, onChange: (Long) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        FieldLabel(label)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(FieldShape).background(V.colors.field)
                .clickable(role = Role.Button, onClickLabel = "Choose date") { open = true }.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(date(millis), style = MaterialTheme.typography.bodyMedium, color = V.colors.text, modifier = Modifier.weight(1f))
            Icon(Icons.Rounded.CalendarMonth, null, tint = V.colors.muted)
        }
    }
    if (open) {
        val state = rememberDatePickerState(initialSelectedDateMillis = localToPicker(millis))
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { onChange(pickerToLocal(it)) }; open = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
}
