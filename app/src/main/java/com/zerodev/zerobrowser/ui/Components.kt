package com.zerodev.zerobrowser.ui

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.zerodev.zerobrowser.core.tr
import com.zerodev.zerobrowser.core.toast

object Nav {
    val stack = mutableStateListOf<String>()
    var arg by mutableStateOf<Any?>(null)
    val top: String get() = stack.lastOrNull() ?: "browser"
    fun go(r: String, a: Any? = null) { arg = a; stack.add(r) }
    fun back() { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
}

@Composable
fun Screen(title: String, actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().zeroBg().systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { Nav.back() }, modifier = Modifier.size(52.dp)) { Icon(Ico.ArrowBack, null, modifier = Modifier.size(28.dp)) }
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f).padding(horizontal = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            actions()
        }
        content()
    }
}

@Composable fun SectionTitle(s: String) {
    Text(s, color = Gold, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp))
}

@Composable
fun GlassColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).glass(), content = content)
}

@Composable
fun SwitchRow(title: String, sub: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = Gold, checkedThumbColor = androidx.compose.ui.graphics.Color.Black))
    }
}

@Composable
fun ClickRow(title: String, sub: String? = null, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Box(Modifier.size(44.dp).glass(CircleShape), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Gold, modifier = Modifier.size(24.dp)) }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** عنصر قائمة/اختصار: أيقونة + نص. `active` يُظهر إطاراً ذهبياً (للخيارات المفعّلة مثل نسخة سطح المكتب). */
class MI(val icon: ImageVector, val label: String, val active: Boolean = false, val on: () -> Unit)

@Composable
fun MenuTile(m: MI, modifier: Modifier = Modifier, height: Dp = 108.dp) {
    val shape = RoundedCornerShape(24.dp)
    Column(modifier.height(height).glass(shape).then(if (m.active) Modifier.border(2.dp, Gold, shape) else Modifier)
        .clickable { m.on() }.padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(m.icon, null, tint = Gold, modifier = Modifier.size(32.dp))
        Spacer(Modifier.height(8.dp))
        Text(m.label, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, lineHeight = 17.sp)
    }
}

@Composable
fun MenuSection(title: String?, items: List<MI>, cols: Int = 3) {
    if (title != null) SectionTitle(title)
    items.chunked(cols).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { m -> MenuTile(m, Modifier.weight(1f)) }
            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
fun Empty(text: String, icon: ImageVector = Ico.Info) {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(icon, null, tint = Gold.copy(alpha = 0.7f), modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(12.dp))
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, ok: String = t("تأكيد", "Confirm"), danger: Boolean = false, onOk: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title, fontWeight = FontWeight.Bold) }, text = { Text(text) },
        confirmButton = { TextButton(onClick = { onOk(); onDismiss() }) { Text(ok, color = if (danger) MaterialTheme.colorScheme.error else Gold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("إلغاء", "Cancel")) } })
}

@Composable
fun InputDialog(title: String, initial: String = "", label: String = "", singleLine: Boolean = true, secret: Boolean = false,
                onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var v by remember { mutableStateOf(initial) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(v, { v = it }, label = { if (label.isNotEmpty()) Text(label) }, singleLine = singleLine, modifier = Modifier.fillMaxWidth(),
                visualTransformation = if (secret) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None)
        },
        confirmButton = { TextButton(onClick = { onDone(v); onDismiss() }) { Text(t("حفظ", "Save"), color = Gold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("إلغاء", "Cancel")) } })
}

@Composable
fun rememberVoice(onText: (String) -> Unit): () -> Unit {
    val l = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(onText)
    }
    return {
        try { l.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)) }
        catch (e: Exception) { toast(tr("البحث الصوتي غير متاح على جهازك", "Voice search is unavailable on this device")) }
    }
}

@Composable
fun rememberQr(onText: (String) -> Unit): () -> Unit {
    val prompt = t("وجّه الكاميرا نحو رمز QR", "Point the camera at a QR code")
    val l = rememberLauncherForActivityResult(ScanContract()) { r -> r.contents?.let(onText) }
    return { l.launch(ScanOptions().setPrompt(prompt).setBeepEnabled(false).setOrientationLocked(false)
        .setDesiredBarcodeFormats(ScanOptions.QR_CODE)) }
}

@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label, maxLines = 1) },
        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Gold, selectedLabelColor = androidx.compose.ui.graphics.Color.Black))
}

@Composable
fun GoldButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = androidx.compose.ui.graphics.Color.Black)) { Text(text, fontWeight = FontWeight.Bold) }
}

fun fmtDate(ms: Long): String = java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(ms))
