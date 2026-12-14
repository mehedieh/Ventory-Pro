package com.mehedieh.ventorypro.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.mehedieh.ventorypro.core.Dates
import com.mehedieh.ventorypro.core.Money
import com.mehedieh.ventorypro.data.db.StockStatus
import com.mehedieh.ventorypro.data.prefs.AppSettings
import com.mehedieh.ventorypro.ui.theme.V
import java.io.File

val LocalAppSettings = staticCompositionLocalOf { AppSettings() }
val LocalImagesDir = staticCompositionLocalOf<File?> { null }

@Composable fun money(minor: Long, compact: Boolean = false) = Money.format(minor, LocalAppSettings.current.currency.symbol, compact)
@Composable fun date(millis: Long) = Dates.format(millis, LocalAppSettings.current.dateFormat)
@Composable fun dateTime(millis: Long) = Dates.format(millis, LocalAppSettings.current.dateFormat + ", HH:mm")

val CardShape = RoundedCornerShape(22.dp)
val FieldShape = RoundedCornerShape(12.dp)

@Composable
fun VCard(
    modifier: Modifier = Modifier,
    color: Color = V.colors.card,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .clip(CardShape)
            .background(color)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** Screen header in the reference style: large title left, pill action right. */
@Composable
fun MainHeader(title: String, action: (@Composable RowScope.() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.headlineMedium, color = V.colors.text, modifier = Modifier.weight(1f))
        action?.invoke(this)
    }
}

/** Sub-screen header: circular back, centred title, optional trailing action. */
@Composable
fun SubHeader(title: String, onBack: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Box(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
        RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack, Modifier.align(Alignment.CenterStart))
        Text(
            title, style = MaterialTheme.typography.titleLarge, color = V.colors.text,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 56.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Box(Modifier.align(Alignment.CenterEnd)) { trailing?.invoke() }
    }
}

@Composable
fun RoundIcon(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = V.colors.text, bg: Color = V.colors.card) {
    Box(
        modifier.size(44.dp).clip(CircleShape).background(bg).clickable(role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, tint = tint, modifier = Modifier.size(21.dp)) }
}

@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(
        modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(50)).background(V.colors.card)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint = V.colors.text); Spacer(Modifier.width(6.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, color = V.colors.text)
    }
}

enum class BtnStyle { PRIMARY, DANGER, SOFT, SUCCESS_SOFT, DANGER_SOFT, OUTLINE }

@Composable
fun VButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: BtnStyle = BtnStyle.PRIMARY,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
    height: Dp = 52.dp,
) {
    val c = V.colors
    val (bg, fg) = when (style) {
        BtnStyle.PRIMARY -> c.brand to c.onBrand
        BtnStyle.DANGER -> c.danger to Color.White
        BtnStyle.SOFT -> c.card to c.text
        BtnStyle.SUCCESS_SOFT -> c.card to c.success
        BtnStyle.DANGER_SOFT -> c.card to c.danger
        BtnStyle.OUTLINE -> Color.Transparent to c.text
    }
    val animBg by animateColorAsState(if (enabled) bg else bg.copy(alpha = 0.45f), label = "btn")
    Row(
        modifier.height(height).clip(RoundedCornerShape(14.dp)).background(animBg)
            .then(if (style == BtnStyle.OUTLINE) Modifier.border(BorderStroke(1.dp, c.line), RoundedCornerShape(14.dp)) else Modifier)
            .clickable(enabled = enabled && !loading, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(20.dp), color = fg, strokeWidth = 2.dp)
        else {
            if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint = fg); Spacer(Modifier.width(8.dp)) }
            Text(text, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = V.colors.text, modifier = modifier.padding(bottom = 6.dp, top = 12.dp))
}

@Composable
fun VTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = label ?: "",
    keyboard: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    minLines: Int = 1,
    error: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
) {
    Column(modifier) {
        if (label != null) FieldLabel(label)
        val c = V.colors
        TextField(
            value = value, onValueChange = onValueChange, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(placeholder, color = c.faint, style = MaterialTheme.typography.bodyMedium) },
            singleLine = singleLine, minLines = minLines, enabled = enabled, readOnly = readOnly,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            textStyle = MaterialTheme.typography.bodyMedium, shape = FieldShape,
            leadingIcon = leading, trailingIcon = trailing, isError = error != null,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = c.field, unfocusedContainerColor = c.field, disabledContainerColor = c.field,
                errorContainerColor = c.field, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent, errorIndicatorColor = Color.Transparent,
                focusedTextColor = c.text, unfocusedTextColor = c.text, cursorColor = c.brandDeep,
            ),
        )
        if (error != null) Text(error, color = c.danger, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp, start = 4.dp))
    }
}

/** Text field with suggestion dropdown (free text allowed). */
@Composable
fun SuggestField(
    value: String,
    onValueChange: (String) -> Unit,
    suggestions: List<String>,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = label ?: "",
) {
    var open by remember { mutableStateOf(false) }
    val filtered = remember(value, suggestions) {
        suggestions.filter { it.contains(value, true) && !it.equals(value, true) }.take(6)
    }
    Box(modifier) {
        VTextField(value, { onValueChange(it); open = true }, label = label, placeholder = placeholder,
            trailing = if (suggestions.isNotEmpty()) ({ IconButton(onClick = { open = !open }) { Icon(Icons.Rounded.ArrowDropDown, "Show options") } }) else null)
        DropdownMenu(expanded = open && (filtered.isNotEmpty() || value.isEmpty() && suggestions.isNotEmpty()), onDismissRequest = { open = false }) {
            (if (value.isEmpty()) suggestions.take(8) else filtered).forEach { s ->
                DropdownMenuItem(text = { Text(s) }, onClick = { onValueChange(s); open = false })
            }
        }
    }
}

@Composable
fun <T> SelectField(
    label: String?,
    options: List<T>,
    selected: T,
    display: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        if (label != null) FieldLabel(label)
        Box {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(FieldShape).background(V.colors.field)
                    .clickable(role = Role.DropdownList) { open = true }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(display(selected), style = MaterialTheme.typography.bodyMedium, color = V.colors.text, modifier = Modifier.weight(1f))
                Icon(Icons.Rounded.ArrowDropDown, null, tint = V.colors.muted)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { o -> DropdownMenuItem(text = { Text(display(o)) }, onClick = { onSelect(o); open = false }) }
            }
        }
    }
}

@Composable
fun StatusPill(status: StockStatus, onBrand: Boolean = false) {
    val c = V.colors
    val (text, fg, bg) = when (status) {
        StockStatus.IN -> Triple("In Stock", c.success, c.successSoft)
        StockStatus.LOW -> Triple("Low Stock", c.warning, c.warningSoft)
        StockStatus.OUT -> Triple("Out of Stock", c.danger, c.dangerSoft)
    }
    Tag(text, if (onBrand) Color.White else fg, if (onBrand) Color.White.copy(alpha = 0.22f) else bg)
}

@Composable
fun Tag(text: String, fg: Color, bg: Color) {
    Text(
        text, color = fg, style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

/** Search circle + chip row exactly as in the reference inventory screen. */
@Composable
fun <T> ChipRow(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
) {
    LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
        if (leading != null) item { leading() }
        items(options) { o ->
            val sel = o == selected
            Box(
                Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (sel) V.colors.brandSoft else V.colors.card)
                    .then(if (sel) Modifier else Modifier.border(1.dp, V.colors.line, RoundedCornerShape(12.dp)))
                    .clickable(role = Role.Tab) { onSelect(o) }.padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label(o), style = MaterialTheme.typography.labelMedium, color = if (sel) V.colors.brandDeep else V.colors.text)
            }
        }
    }
}

/** Non-lazy chip row for use inside dialogs (lazy layouts don't support intrinsic measurement). */
@Composable
fun <T> SimpleChipRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { o ->
            val sel = o == selected
            Box(
                Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (sel) V.colors.brandSoft else V.colors.bg)
                    .clickable(role = Role.Tab) { onSelect(o) }.padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label(o), style = MaterialTheme.typography.labelMedium, color = if (sel) V.colors.brandDeep else V.colors.text) }
        }
    }
}

@Composable
fun SearchCircle(onClick: () -> Unit) = RoundIcon(Icons.Rounded.Search, "Search", onClick, Modifier.size(40.dp))

@Composable
fun ProductThumb(imagePath: String?, modifier: Modifier = Modifier, size: Dp = 56.dp, bg: Color = V.colors.bg) {
    val dir = LocalImagesDir.current
    Box(modifier.size(size).clip(RoundedCornerShape(12.dp)).background(bg), contentAlignment = Alignment.Center) {
        val f = imagePath?.let { p -> dir?.let { File(it, p) } }
        if (f != null && f.exists()) {
            AsyncImage(model = f, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Rounded.Inventory2, null, tint = V.colors.faint, modifier = Modifier.size(size * 0.45f))
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, message: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(V.colors.brandSoft), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = V.colors.brandDeep, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = V.colors.text, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = V.colors.muted, textAlign = TextAlign.Center)
        if (action != null) { Spacer(Modifier.height(18.dp)); action() }
    }
}

@Composable
fun Loading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = V.colors.brand) }
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) {
                Text(confirm, color = if (destructive) V.colors.danger else V.colors.brandDeep, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = V.colors.muted) } },
        containerColor = V.colors.card,
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 20.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = V.colors.text, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun KeyValue(label: String, value: String, valueColor: Color = V.colors.text, bold: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(V.colors.bg).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = V.colors.text, modifier = Modifier.weight(1f))
        Text(value, style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall, color = valueColor)
    }
}

@Composable
fun ListRow(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(V.colors.card)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { leading(); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = V.colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = V.colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) { Spacer(Modifier.width(8.dp)); trailing() }
    }
}

@Composable
fun IconBubble(icon: ImageVector, tint: Color, bg: Color, size: Dp = 44.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.48f))
    }
}

@Composable
fun PremiumLock(feature: String, onUpgrade: () -> Unit, modifier: Modifier = Modifier) {
    VCard(modifier.fillMaxWidth(), color = V.colors.brandSoft) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Lock, null, tint = V.colors.brandDeep)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Premium feature", style = MaterialTheme.typography.titleSmall, color = V.colors.text)
                Text(feature, style = MaterialTheme.typography.bodySmall, color = V.colors.muted)
            }
            Spacer(Modifier.width(8.dp))
            Surface(onClick = onUpgrade, shape = RoundedCornerShape(10.dp), color = V.colors.brand) {
                Text("Upgrade", color = V.colors.onBrand, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            }
        }
    }
}
