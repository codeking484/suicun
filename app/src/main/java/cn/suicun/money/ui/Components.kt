@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package cn.suicun.money.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import cn.suicun.money.data.*
import cn.suicun.money.domain.money
import java.time.*
import java.time.format.DateTimeFormatter

fun categoryIcon(name: String): ImageVector = when(name) {
    "food" -> Icons.Outlined.Restaurant
    "shopping" -> Icons.Outlined.ShoppingBag
    "transport" -> Icons.Outlined.DirectionsBus
    "home" -> Icons.Outlined.Home
    "play" -> Icons.Outlined.SportsEsports
    "daily" -> Icons.Outlined.Coffee
    "health" -> Icons.Outlined.FavoriteBorder
    "study" -> Icons.Outlined.School
    "gift" -> Icons.Outlined.CardGiftcard
    "pet" -> Icons.Outlined.Pets
    "travel" -> Icons.Outlined.FlightTakeoff
    "work" -> Icons.Outlined.WorkOutline
    "growth" -> Icons.AutoMirrored.Outlined.TrendingUp
    else -> Icons.Outlined.MoreHoriz
}
@Composable
fun AppCard(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surface, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = color) { Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content) }
}
@Composable
fun SectionHeading(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (action != null) TextButton(onClick = onAction) { Text(action, style = MaterialTheme.typography.labelMedium); Icon(Icons.Outlined.ChevronRight, null, Modifier.size(16.dp)) }
    }
}
@Composable
fun Amount(cents: Long, hidden: Boolean, modifier: Modifier = Modifier, large: Boolean = false, color: Color = MaterialTheme.colorScheme.onSurface, prefix: String = "¥ " ) {
    Text(prefix + money(cents, hidden), modifier, color = color, style = if (large) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
@Composable
fun Muted(text: String, modifier: Modifier = Modifier) { Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
@Composable
fun IconTile(icon: ImageVector, color: Color = MaterialTheme.colorScheme.primary, size: Dp = 42.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(14.dp)).background(color.copy(alpha = .12f)), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(size * .5f), tint = color) }
}
@Composable
fun CategoryBadge(category: Category?) = IconTile(categoryIcon(category?.icon ?: "other"), Palette[(category?.colorIndex ?: 0).coerceIn(0, 5)])
@Composable
fun EmptyState(title: String, detail: String, icon: ImageVector = Icons.AutoMirrored.Outlined.ReceiptLong, button: String? = null, onClick: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        IconTile(icon, size = 64.dp)
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (button != null) FilledTonalButton(onClick) { Text(button) }
    }
}
@Composable
fun MonthPicker(month: YearMonth, onChange: (YearMonth) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onChange(month.minusMonths(1)) }, enabled = month > YearMonth.of(1900, 1)) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "上个月") }
        Text("${month.year}年${month.monthValue}月", style = MaterialTheme.typography.titleSmall)
        IconButton(onClick = { onChange(month.plusMonths(1)) }, enabled = month < YearMonth.now()) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "下个月") }
    }
}
@Composable
fun EntryRow(entry: Entry, data: LedgerData, hidden: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (entry.type == EntryType.TRANSFER) IconTile(Icons.Outlined.SwapHoriz) else CategoryBadge(data.category(entry.categoryId))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(if (entry.type == EntryType.TRANSFER) "账户转账" else data.category(entry.categoryId)?.name ?: "未分类", style = MaterialTheme.typography.titleSmall)
            Text(if (entry.type == EntryType.TRANSFER) "${data.accountName(entry.accountId)} → ${data.accountName(entry.toAccountId)}" else listOfNotNull(entry.note.takeIf { it.isNotBlank() }, data.accountName(entry.accountId)).joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text((when(entry.type) { EntryType.EXPENSE -> "−"; EntryType.INCOME -> "+"; else -> "" }) + money(entry.amountCents, hidden), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall, color = when(entry.type) { EntryType.INCOME -> MaterialTheme.colorScheme.primary; EntryType.EXPENSE -> MaterialTheme.colorScheme.onSurface; else -> MaterialTheme.colorScheme.onSurfaceVariant })
            if (entry.type == EntryType.TRANSFER) Muted("不计收支")
        }
    }
}
@Composable
fun ChoiceChips(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (id, name) -> FilterChip(selected == id, { onSelect(id) }, label = { Text(name) }) }
    }
}
@Composable
fun SelectField(label: String, selected: String, options: List<Pair<String, String>>, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedCard(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent)) {
            Row(Modifier.padding(14.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Muted(label); Text(options.find { it.first == selected }?.second ?: "请选择", style = MaterialTheme.typography.bodyLarge) }
                Icon(Icons.Outlined.ExpandMore, null)
            }
        }
        DropdownMenu(expanded, { expanded = false }, Modifier.heightIn(max = 320.dp)) {
            options.forEach { (id, name) -> DropdownMenuItem(text = { Text(name) }, onClick = { onSelect(id); expanded = false }, trailingIcon = { if (id == selected) Icon(Icons.Outlined.Check, null) }) }
        }
    }
}
@Composable
fun DayPicker(initial: Long, future: Boolean = false, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial * 86_400_000, yearRange = 1900..2200, selectableDates = object : SelectableDates {
        override fun isSelectableDate(utcTimeMillis: Long): Boolean = future || utcTimeMillis / 86_400_000 <= LocalDate.now().toEpochDay()
    })
    DatePickerDialog(onDismissRequest = onDismiss, confirmButton = { TextButton({ state.selectedDateMillis?.let { onPick(it / 86_400_000) } }, enabled = state.selectedDateMillis != null) { Text("确定") } }, dismissButton = { TextButton(onDismiss) { Text("取消") } }) { DatePicker(state, title = { Text("选择日期", Modifier.padding(24.dp)) }, showModeToggle = true) }
}
@Composable
fun DateField(label: String, value: Long, future: Boolean = false, onChange: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedCard(onClick = { open = true }, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(), colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent)) {
        Row(Modifier.padding(14.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column { Muted(label); Text(LocalDate.ofEpochDay(value).format(DateTimeFormatter.ofPattern("yyyy年M月d日"))) }
            Icon(Icons.Outlined.CalendarToday, null, Modifier.size(22.dp))
        }
    }
    if (open) DayPicker(value, future, { open = false }) { onChange(it); open = false }
}
@Composable
fun ConfirmDialog(title: String, text: String, confirm: String = "确认删除", busy: Boolean = false, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(onDismissRequest = { if (!busy) onDismiss() }, title = { Text(title) }, text = { Text(text) }, confirmButton = { TextButton(onConfirm, enabled = !busy) { Text(confirm, color = MaterialTheme.colorScheme.error) } }, dismissButton = { TextButton(onDismiss, enabled = !busy) { Text("取消") } })
}
