package com.santiyetakip.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.santiyetakip.app.Dosyalar
import com.santiyetakip.app.veri.Blok
import com.santiyetakip.app.veri.Davet
import com.santiyetakip.app.veri.Durum
import com.santiyetakip.app.veri.Kalem
import com.santiyetakip.app.veri.Kisi
import com.santiyetakip.app.veri.Kurallar
import com.santiyetakip.app.veri.Merkez
import com.santiyetakip.app.veri.Rol
import com.santiyetakip.app.veri.Santiye
import com.santiyetakip.app.veri.saatYaz
import com.santiyetakip.app.veri.tarih

@Composable
fun AyarlarEkrani(merkez: Merkez, d: Durum, ben: Kisi) {
    var santiye by remember { mutableStateOf<Santiye?>(null) }
    var kisi by remember { mutableStateOf<Kisi?>(null) }
    var cikis by remember { mutableStateOf(false) }

    santiye?.let { SantiyeFormu(it, { santiye = null }) { s -> merkez.santiyeKaydet(s); merkez.santiyeSec(s.id); santiye = null }; return }
    kisi?.let { k ->
        KisiFormu(merkez, d, ben, k) { kisi = null }
        return
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (ben.rol == Rol.YONETICI) {
            item {
                Bolme("Şantiyeler") {
                    d.santiyeler.forEach { s ->
                        Row(Modifier.fillMaxWidth().clickable { santiye = s }.padding(vertical = 8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(s.ad, style = MaterialTheme.typography.titleSmall)
                                Text(s.bloklar.joinToString(", ") { "${it.ad} ${it.katlar.size} kat" }, style = MaterialTheme.typography.bodySmall)
                            }
                            Text("Düzenle", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    OutlinedButton(onClick = { santiye = yeniSantiye(merkez, d.santiyeler.isEmpty()) }, Modifier.fillMaxWidth()) { Text("Şantiye ekle") }
                }
            }
            item {
                Bolme("Kişiler") {
                    d.kisiler.forEach { k ->
                        Row(Modifier.fillMaxWidth().clickable { kisi = k }.padding(vertical = 8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(k.ad + if (k.aktif) "" else " (çıkarıldı)", style = MaterialTheme.typography.titleSmall)
                                Text(k.rol.ad, style = MaterialTheme.typography.bodySmall)
                            }
                            Text("Düzenle", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    OutlinedButton(onClick = { kisi = Kisi(merkez.yeniKimlik(), "", Rol.KULLANICI) }, Modifier.fillMaxWidth()) { Text("Kişi ekle") }
                }
            }
        }
        item {
            Bolme("Bu telefon") {
                Satir("Giren", ben.ad)
                Satir("Yetki", ben.rol.ad)
                Satir("Son eşitleme", saatYaz(d.sonEsitleme).ifBlank { "henüz yok" })
                if (d.bekleyen > 0) Satir("Gönderilmeyi bekleyen", d.bekleyen.toString())
                TextButton(onClick = { cikis = true }) { Text("Bu telefondan çık", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
    if (cikis) Onay(
        "Çıkılsın mı?",
        (if (d.bekleyen > 0) "DİKKAT: ${d.bekleyen} kayıt henüz Drive'a gitmedi, çıkarsan silinir. " else "") +
            "Yeniden girmek için yeni kod gerekir. Drive'daki kayıtlar silinmez.",
        "Çık", { cikis = false }
    ) { merkez.cikis() }
}

/** İlk şantiye için Bilkent'in bilinen kat sayıları hazır gelir; hepsi değiştirilebilir. */
private fun yeniSantiye(merkez: Merkez, ilk: Boolean) = Santiye(
    merkez.yeniKimlik(), if (ilk) "Bilkent" else "",
    bloklar = if (ilk) listOf(
        Blok("A", "A blok", Kurallar.katlar(0, false, 27, false)),
        Blok("B", "B blok", Kurallar.katlar(0, false, 5, false))
    ) else listOf(Blok("A", "A blok", Kurallar.katlar(0, false, 5, false))),
    kalemler = Kurallar.ORNEK_KALEMLER
)

@Composable
private fun SayiAlani(ad: String, deger: Int, enCok: Int, modifier: Modifier = Modifier, degis: (Int) -> Unit) {
    var yazi by remember { mutableStateOf(deger.toString()) }
    OutlinedTextField(
        yazi, { y -> yazi = y.filter { it.isDigit() }.take(3); degis((yazi.toIntOrNull() ?: 0).coerceAtMost(enCok)) },
        modifier, label = { Text(ad) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
    )
}

@Composable
private fun Secenek(ad: String, secili: Boolean, degis: (Boolean) -> Unit) =
    Row(Modifier.clickable { degis(!secili) }, verticalAlignment = Alignment.CenterVertically) { Checkbox(secili, degis); Text(ad) }

private fun yeniId(on: String, var_: List<String>): String = generateSequence(1) { it + 1 }.map { "$on$it" }.first { it !in var_ }

@Composable
private fun SantiyeFormu(ilk: Santiye, kapat: () -> Unit, kaydet: (Santiye) -> Unit) {
    var s by remember { mutableStateOf(ilk) }
    var vazgec by remember { mutableStateOf(false) }
    val geri = { if (s == ilk) kapat() else vazgec = true }
    BackHandler { geri() }
    val hata = when {
        s.ad.isBlank() -> "Şantiyeye bir ad ver"
        s.bloklar.isEmpty() || s.bloklar.any { it.katlar.isEmpty() } -> "Her blokta en az bir kat olmalı"
        s.kalemler.isEmpty() || s.kalemler.any { it.ad.isBlank() } -> "Her iş kaleminin adı olmalı"
        Kurallar.donguVar(s.kalemler) -> "İş sırası kendi kendine dönüyor, \"önce bitecek\" seçimlerini düzelt"
        else -> null
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Şantiye", style = MaterialTheme.typography.headlineSmall)
        Alan("Şantiye adı", s.ad) { s = s.copy(ad = it) }
        Alan("Raporda yazacak işin adı", s.isAdi) { s = s.copy(isAdi = it) }
        Alan("Şantiye şefi", s.sef) { s = s.copy(sef = it) }
        TarihAlani("İşe başlama", tarih(s.baslangic), temizle = true) { s = s.copy(baslangic = it?.toString() ?: "") }
        Text("Başlama tarihini girersen her işin planlanan bitişi sürelerden hesaplanır ve geciken iş turuncu olur.", style = MaterialTheme.typography.bodySmall)

        Text("Bloklar", style = MaterialTheme.typography.titleMedium)
        s.bloklar.forEach { b ->
            androidx.compose.runtime.key(b.id) {
                BlokKarti(b, { y -> s = s.copy(bloklar = s.bloklar.map { if (it.id == b.id) y else it }) },
                    if (s.bloklar.size > 1) ({ s = s.copy(bloklar = s.bloklar - b) }) else null)
            }
        }
        OutlinedButton(onClick = {
            val id = yeniId("BL", s.bloklar.map { it.id })
            s = s.copy(bloklar = s.bloklar + Blok(id, "${('A' + s.bloklar.size.coerceAtMost(25))} blok", Kurallar.katlar(0, false, 5, false)))
        }, Modifier.fillMaxWidth()) { Text("Blok ekle") }

        Text("İş kalemleri ve sıraları", style = MaterialTheme.typography.titleMedium)
        s.kalemler.forEachIndexed { n, k ->
            androidx.compose.runtime.key(k.id) {
                KalemKarti(k, s.kalemler,
                    degis = { y -> s = s.copy(kalemler = s.kalemler.map { if (it.id == k.id) y else it }) },
                    yukari = if (n > 0) ({ s = s.copy(kalemler = s.kalemler.toMutableList().apply { add(n - 1, removeAt(n)) }) }) else null,
                    sil = {
                        s = s.copy(kalemler = s.kalemler.filter { it.id != k.id }.map { it.copy(once = it.once - k.id, altKat = it.altKat - k.id) })
                    })
            }
        }
        OutlinedButton(onClick = { s = s.copy(kalemler = s.kalemler + Kalem(yeniId("k", s.kalemler.map { it.id }), "", 1)) }, Modifier.fillMaxWidth()) { Text("İş kalemi ekle") }

        if (hata != null) Uyari(hata)
        Button(onClick = { kaydet(s) }, Modifier.fillMaxWidth(), enabled = hata == null) { Text("Kaydet") }
        TextButton(onClick = geri, Modifier.fillMaxWidth()) { Text("Vazgeç") }
    }
    if (vazgec) Onay("Değişiklikler silinsin mi?", "Yaptığın değişiklikler kaydedilmedi.", "Sil", { vazgec = false }, kapat)
}

@Composable
private fun BlokKarti(b: Blok, degis: (Blok) -> Unit, sil: (() -> Unit)?) {
    var bodrum by remember { mutableStateOf(b.katlar.count { it.startsWith("B") }) }
    var normal by remember { mutableStateOf(b.katlar.count { it.startsWith("N") }) }
    var zemin by remember { mutableStateOf("Z" in b.katlar) }
    var temel by remember { mutableStateOf(Kurallar.TEMEL in b.katlar) }
    fun yaz() = degis(b.copy(katlar = Kurallar.katlar(bodrum, zemin, normal, temel)))
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Alan("Blok adı", b.ad) { degis(b.copy(ad = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SayiAlani("Kat sayısı", normal, 150, Modifier.weight(1f)) { normal = it; yaz() }
                SayiAlani("Bodrum", bodrum, 20, Modifier.weight(1f)) { bodrum = it; yaz() }
            }
            Row {
                Secenek("Ayrıca zemin kat", zemin) { zemin = it; yaz() }
                Secenek("Temel", temel) { temel = it; yaz() }
            }
            if (sil != null) TextButton(onClick = sil) { Text("Bloğu çıkar", color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun KalemKarti(k: Kalem, hepsi: List<Kalem>, degis: (Kalem) -> Unit, yukari: (() -> Unit)?, sil: () -> Unit) {
    var acik by remember { mutableStateOf(k.ad.isBlank()) }
    val adlar = hepsi.associate { it.id to it.ad }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth().clickable { acik = !acik }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(k.ad.ifBlank { "Yeni kalem" }, style = MaterialTheme.typography.titleSmall)
                    val kosul = (k.once.mapNotNull { adlar[it] } + k.altKat.mapNotNull { adlar[it] }.map { "alt kat $it" }).joinToString(", ")
                    Text(if (k.genel) "Sıraya bağlı değil" else if (kosul.isBlank()) "Önce bitecek iş yok" else "Önce: $kosul", style = MaterialTheme.typography.bodySmall)
                }
                Text(if (acik) "Kapat" else "Düzenle", color = MaterialTheme.colorScheme.primary)
            }
            if (acik) {
                Alan("Kalem adı", k.ad) { degis(k.copy(ad = it)) }
                SayiAlani(if (k.genel) "Süre (gün)" else "Bir katta süre (gün)", k.sure, 999, Modifier.fillMaxWidth()) { degis(k.copy(sure = it.coerceAtLeast(1))) }
                Secenek("Sıraya bağlı değil, hiç kilitlenmesin", k.genel) { degis(k.copy(genel = it, once = if (it) emptyList() else k.once, altKat = if (it) emptyList() else k.altKat)) }
                if (!k.genel) {
                    val digerleri = hepsi.filter { !it.genel && it.ad.isNotBlank() }.map { it.id to it.ad }
                    CokluSecim("Aynı katta önce bitecek", digerleri.filter { it.first != k.id }, k.once) { degis(k.copy(once = it)) }
                    CokluSecim("Alt katta önce bitecek", digerleri, k.altKat) { degis(k.copy(altKat = it)) }
                    Secenek("Temelde de var", k.temel) { degis(k.copy(temel = it)) }
                }
                Row {
                    if (yukari != null) TextButton(onClick = yukari) { Text("Yukarı al") }
                    TextButton(onClick = sil) { Text("Kalemi çıkar", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

@Composable
private fun KisiFormu(merkez: Merkez, d: Durum, ben: Kisi, ilk: Kisi, kapat: () -> Unit) {
    val context = LocalContext.current
    var k by remember { mutableStateOf(ilk) }
    var kod by remember { mutableStateOf<String?>(null) }
    var cikar by remember { mutableStateOf(false) }
    BackHandler { kapat() }
    val kendim = k.id == ben.id
    val kalemler = d.santiyeler.flatMap { it.kalemler }.distinctBy { it.id }.map { it.id to it.ad }
    val bloklar = d.santiyeler.flatMap { s -> s.bloklar }.distinctBy { it.id }.map { it.id to it.ad }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Kişi", style = MaterialTheme.typography.headlineSmall)
        Alan("Adı", k.ad) { k = k.copy(ad = it) }
        if (!kendim) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Rol.entries.forEach { r -> FilterChip(k.rol == r, { k = k.copy(rol = r) }, { Text(r.ad) }) }
            }
            Text(
                when (k.rol) {
                    Rol.YONETICI -> "Her şeyi görür, değiştirir ve kişileri yönetir."
                    Rol.KULLANICI -> "Günlüğe kayıt girer, yalnız aşağıda seçtiğin kısımda iş işaretler."
                    Rol.GOZLEMCI -> "Yalnız bakar, hiçbir şeyi değiştiremez."
                }, style = MaterialTheme.typography.bodySmall
            )
            if (k.rol == Rol.KULLANICI) {
                CokluSecim("İşaretleyebileceği işler", kalemler, k.kalemler) { k = k.copy(kalemler = it) }
                if (bloklar.size > 1) CokluSecim("Bloklar (seçmezsen hepsi)", bloklar, k.bloklar) { k = k.copy(bloklar = it) }
            }
        }
        Button(onClick = { merkez.kisiKaydet(k.copy(aktif = true)); if (kendim) kapat() }, Modifier.fillMaxWidth(), enabled = k.ad.isNotBlank() && k != ilk) { Text("Kaydet") }

        if (!kendim) Bolme("Giriş kodu") {
            val gonderildi = kod != null && d.bekleyen == 0
            if (kod == null) {
                Text("Kod üretip kişiye gönderirsin. Kod 7 gün geçerlidir ve bir kez kullanılır.", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = {
                    val y = Davet.yeniKod()
                    merkez.kisiKaydet(k.copy(aktif = true), y)
                    kod = y
                }, Modifier.fillMaxWidth(), enabled = k.ad.isNotBlank()) { Text("Kaydet ve giriş kodu üret") }
            } else {
                Text(Davet.yaz(kod!!), style = MaterialTheme.typography.headlineSmall)
                if (!gonderildi) Text("Kod Drive'a kaydediliyor. İnternet bağlantısı gerekli.", style = MaterialTheme.typography.bodySmall)
                Button(onClick = { Dosyalar.metinPaylas(context, Davet.mesaj(k.ad, d.adres, kod!!)) }, Modifier.fillMaxWidth(), enabled = gonderildi) { Text("Daveti gönder") }
            }
        }
        if (!kendim && d.kisiler.any { it.id == k.id && it.aktif }) {
            TextButton(onClick = { merkez.cihazCikar(k.id) }) { Text("Telefonlarından çıkış yaptır") }
            TextButton(onClick = { cikar = true }) { Text("Kişiyi çıkar", color = MaterialTheme.colorScheme.error) }
        }
        TextButton(onClick = kapat, Modifier.fillMaxWidth()) { Text("Geri") }
    }
    if (cikar) Onay("${k.ad} çıkarılsın mı?", "Uygulamaya artık giremez. Eski kayıtları adıyla birlikte kalır.", "Çıkar", { cikar = false }) {
        merkez.kisiKaydet(k.copy(aktif = false)); kapat()
    }
}
