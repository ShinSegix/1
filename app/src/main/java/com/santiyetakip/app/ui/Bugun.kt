package com.santiyetakip.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.santiyetakip.app.veri.BIRIMLER
import com.santiyetakip.app.veri.Durum
import com.santiyetakip.app.veri.Ek
import com.santiyetakip.app.veri.Kayit
import com.santiyetakip.app.veri.Kisi
import com.santiyetakip.app.veri.Kurallar
import com.santiyetakip.app.veri.Merkez
import com.santiyetakip.app.veri.Raporlar
import com.santiyetakip.app.veri.Rol
import com.santiyetakip.app.veri.Santiye
import com.santiyetakip.app.veri.Tur
import com.santiyetakip.app.veri.imza
import java.time.LocalDate

@Composable
fun BugunEkrani(merkez: Merkez, d: Durum, s: Santiye, ben: Kisi, gun: LocalDate, gunSec: (LocalDate) -> Unit) {
    var turSecimi by remember { mutableStateOf(false) }
    var duzenlenen by remember { mutableStateOf<Kayit?>(null) }
    var silinecek by remember { mutableStateOf<Kayit?>(null) }
    val simdi = System.currentTimeMillis()
    val acik = Kurallar.gunAcik(s, ben, gun.toString(), d.bugun, simdi)
    val kayitlar = d.kayitlar.filter { it.santiye == s.id && it.gun == gun.toString() }
        .sortedBy { if (it.saat == 0L) Long.MAX_VALUE else it.saat }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            GunSecici(gun, d.bugun, gunSec)
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!acik) item {
                    Uyari("Bu gün kilitli. Yalnız yönetici açabilir.")
                }
                if (ben.rol == Rol.YONETICI && gun < d.bugun.minusDays(Kurallar.DUZELTME_GUNU)) item {
                    val kullaniciyaAcik = (s.acikGunler[gun.toString()] ?: 0) > simdi
                    if (kullaniciyaAcik) Text("Bu gün 24 saatliğine şeflere açık.", style = MaterialTheme.typography.bodyMedium)
                    else OutlinedButton(onClick = { merkez.gunAc(s.id, gun.toString()) }, Modifier.fillMaxWidth()) {
                        Text("Bu günü şeflere 24 saat aç")
                    }
                }
                if (kayitlar.isEmpty()) item {
                    Text(
                        if (acik) "Bu gün için kayıt yok. Aşağıdaki Ekle düğmesiyle başla." else "Bu gün için kayıt girilmemiş.",
                        Modifier.fillMaxWidth().padding(24.dp)
                    )
                }
                items(kayitlar, key = { it.id }) { k ->
                    val duzenlenir = Kurallar.kayitDuzenlenir(s, ben, k, d.bugun, simdi)
                    KayitKarti(merkez, k, if (duzenlenir) ({ duzenlenen = k }) else null)
                }
            }
        }
        if (acik) ExtendedFloatingActionButton(
            text = { Text("Ekle") },
            icon = { Icon(Icons.Default.Add, null) },
            onClick = { turSecimi = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        )
    }

    if (turSecimi) AlertDialog(
        onDismissRequest = { turSecimi = false },
        title = { Text("Ne ekliyorsun?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Tur.entries.forEach { t ->
                    TextButton(onClick = {
                        turSecimi = false
                        duzenlenen = Kayit(merkez.yeniKimlik(), s.id, gun.toString(), t.name, birim = if (t.birimSecilir) BIRIMLER.first() else t.birim)
                    }, Modifier.fillMaxWidth()) { Text(t.ad, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { turSecimi = false }) { Text("Vazgeç") } }
    )
    duzenlenen?.let { k ->
        val yeni = d.kayitlar.none { it.id == k.id }
        KayitFormu(merkez, k, yeni, { duzenlenen = null }, { duzenlenen = null; silinecek = k }) { sonuc, ekler ->
            merkez.kayitKaydet(sonuc, ekler)
            duzenlenen = null
        }
    }
    silinecek?.let { k ->
        Onay("Kayıt silinsin mi?", Raporlar.satir(k).ifBlank { Tur.bul(k.tur).ad }, "Sil", { silinecek = null }) { merkez.kayitSil(k.id) }
    }
}

@Composable
fun KayitKarti(merkez: Merkez, k: Kayit, duzenle: (() -> Unit)?) {
    Card(Modifier.fillMaxWidth().then(if (duzenle != null) Modifier.clickable(onClick = duzenle) else Modifier)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(Tur.bul(k.tur).ad, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Raporlar.satir(k).takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
            EkSeridi(merkez, k.ekler)
            Text(imza(k), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KayitFormu(
    merkez: Merkez, ilk: Kayit, yeni: Boolean,
    kapat: () -> Unit, sil: () -> Unit, kaydet: (Kayit, List<Ek>) -> Unit
) {
    val t = Tur.bul(ilk.tur)
    var k by remember(ilk.id) { mutableStateOf(ilk) }
    var yeniEkler by remember(ilk.id) { mutableStateOf(emptyList<Ek>()) }
    val dolu = k.metin.isNotBlank() || k.miktar.isNotBlank() || k.ekler.isNotEmpty()
    AlertDialog(
        onDismissRequest = { if (k == ilk) kapat() },   // yazılanlar yanlış dokunuşla kaybolmasın
        title = { Text(t.ad, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).heightIn(min = 120.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Alan(t.metinAdi, k.metin, tekSatir = false) { k = k.copy(metin = it) }
                if (t.miktarAdi != null) OutlinedTextField(
                    k.miktar, { k = k.copy(miktar = it) }, Modifier.fillMaxWidth(),
                    label = { Text(t.miktarAdi) }, singleLine = true,
                    suffix = { Text(k.birim) },
                    keyboardOptions = KeyboardOptions(keyboardType = if (t == Tur.HAVA) KeyboardType.Text else KeyboardType.Decimal)
                )
                if (t.birimSecilir) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BIRIMLER.forEach { b -> FilterChip(k.birim == b, { k = k.copy(birim = b) }, { Text(b) }) }
                }
                if (t.firmaAdi != null) Alan(t.firmaAdi, k.firma) { k = k.copy(firma = it) }
                Text(if (t == Tur.MALZEME) "İrsaliye fotoğrafı ya da PDF" else "Fotoğraf", style = MaterialTheme.typography.labelLarge)
                EkSeridi(merkez, k.ekler) { e -> k = k.copy(ekler = k.ekler - e) }
                EkDugmeleri(merkez) { e -> yeniEkler = yeniEkler + e; k = k.copy(ekler = k.ekler + e) }
                if (!yeni) TextButton(onClick = sil) { Text("Kaydı sil", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = { kaydet(k, yeniEkler) }, enabled = dolu) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = kapat) { Text("Vazgeç") } }
    )
}

@Composable
fun Satir(sol: String, sag: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(sol, Modifier.weight(1f))
        Text(sag, fontWeight = FontWeight.Bold)
    }
}
