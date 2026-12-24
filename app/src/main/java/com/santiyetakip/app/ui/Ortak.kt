package com.santiyetakip.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.santiyetakip.app.veri.Kurallar.Renk
import com.santiyetakip.app.veri.uzunYaz
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun Tema(icerik: @Composable () -> Unit) {
    val renkler = if (isSystemInDarkTheme()) darkColorScheme(
        primary = Color(0xFFFFB74D), onPrimary = Color(0xFF3E2200), secondaryContainer = Color(0xFF4A3A22)
    ) else lightColorScheme(
        primary = Color(0xFF17324D), secondary = Color(0xFFE07A1F), secondaryContainer = Color(0xFFFFE3C7), onSecondaryContainer = Color(0xFF3E2200)
    )
    MaterialTheme(colorScheme = renkler, content = icerik)
}

/** Kutucuk renkleri açık ve koyu temada aynı kalır, yazı hep koyudur. */
fun Renk.zemin(): Color = when (this) {
    Renk.BITTI -> Color(0xFF81C784)
    Renk.DEVAM -> Color(0xFFFFE082)
    Renk.GECIKTI -> Color(0xFFFFA74D)
    Renk.KILITLI -> Color(0xFFEF9A9A)
    Renk.HAZIR -> Color(0xFFFFFFFF)
}
val KoyuYazi = Color(0xFF212121)

@Composable
fun Bolme(baslik: String, modifier: Modifier = Modifier, icerik: @Composable () -> Unit) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(baslik, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            icerik()
        }
    }
}

@Composable
fun Uyari(metin: String, modifier: Modifier = Modifier, dugme: String? = null, tikla: () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(10.dp)).padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(metin, Modifier.weight(1f).padding(vertical = 8.dp), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
        if (dugme != null) TextButton(onClick = tikla) { Text(dugme) }
    }
}

/** Önceki gün, seçili gün (dokununca takvim), sonraki gün. */
@Composable
fun GunSecici(gun: LocalDate, bugun: LocalDate, sec: (LocalDate) -> Unit) {
    var takvim by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { sec(gun.minusDays(1)) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Önceki gün", Modifier.size(32.dp)) }
        TextButton(onClick = { takvim = true }, Modifier.weight(1f)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    when (gun) { bugun -> "Bugün"; bugun.minusDays(1) -> "Dün"; else -> "Seçili gün" },
                    style = MaterialTheme.typography.labelMedium
                )
                Text(gun.uzunYaz(), style = MaterialTheme.typography.titleMedium)
            }
        }
        IconButton(onClick = { sec(gun.plusDays(1)) }, enabled = gun < bugun) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Sonraki gün", Modifier.size(32.dp))
        }
    }
    if (takvim) Takvim(gun, kapat = { takvim = false }) { sec(if (it > bugun) bugun else it) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Takvim(gun: LocalDate, kapat: () -> Unit, sec: (LocalDate) -> Unit) {
    val durum = rememberDatePickerState(initialSelectedDateMillis = gun.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = kapat,
        confirmButton = {
            TextButton(onClick = {
                durum.selectedDateMillis?.let { sec(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                kapat()
            }) { Text("Seç") }
        },
        dismissButton = { TextButton(onClick = kapat) { Text("Vazgeç") } }
    ) { DatePicker(durum) }
}

@Composable
fun TarihAlani(ad: String, gun: LocalDate?, acik: Boolean = true, temizle: Boolean = false, sec: (LocalDate?) -> Unit) {
    var takvim by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(ad, Modifier.weight(1f))
        TextButton(onClick = { takvim = true }, enabled = acik) { Text(gun?.uzunYaz() ?: "Tarih seç") }
        if (temizle && gun != null && acik) TextButton(onClick = { sec(null) }) { Text("Sil") }
    }
    if (takvim) Takvim(gun ?: LocalDate.now(), { takvim = false }) { sec(it) }
}

@Composable
fun Alan(ad: String, deger: String, modifier: Modifier = Modifier, tekSatir: Boolean = true, degis: (String) -> Unit) {
    OutlinedTextField(deger, degis, modifier.fillMaxWidth(), label = { Text(ad) }, singleLine = tekSatir)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CokluSecim(baslik: String, secenekler: List<Pair<String, String>>, secili: List<String>, degis: (List<String>) -> Unit) {
    Column {
        Text(baslik, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            secenekler.forEach { (id, ad) ->
                FilterChip(id in secili, { degis(if (id in secili) secili - id else secili + id) }, { Text(ad) })
            }
        }
    }
}

@Composable
fun Onay(baslik: String, metin: String, evet: String, kapat: () -> Unit, yap: () -> Unit) {
    AlertDialog(
        onDismissRequest = kapat,
        title = { Text(baslik) },
        text = { Text(metin) },
        confirmButton = { TextButton(onClick = { kapat(); yap() }) { Text(evet) } },
        dismissButton = { TextButton(onClick = kapat) { Text("Vazgeç") } }
    )
}

@Composable
fun Renkli(renk: Color, metin: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(14.dp).background(renk, RoundedCornerShape(3.dp)))
        Text(metin, style = MaterialTheme.typography.labelMedium)
    }
}

val InceCizgi = BorderStroke(1.dp, Color(0xFF9E9E9E))

@Composable
fun Modifier.ustBosluk(): Modifier = this.then(Modifier.statusBarsPadding())
