package com.santiyetakip.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.santiyetakip.app.veri.BITTI
import com.santiyetakip.app.veri.BOS
import com.santiyetakip.app.veri.DEVAM
import com.santiyetakip.app.veri.Durum
import com.santiyetakip.app.veri.Ek
import com.santiyetakip.app.veri.Is
import com.santiyetakip.app.veri.Kisi
import com.santiyetakip.app.veri.Kurallar
import com.santiyetakip.app.veri.Kurallar.Hucre
import com.santiyetakip.app.veri.Merkez
import com.santiyetakip.app.veri.Rol
import com.santiyetakip.app.veri.Santiye
import com.santiyetakip.app.veri.gunYaz
import com.santiyetakip.app.veri.imza
import com.santiyetakip.app.veri.kisaYaz
import com.santiyetakip.app.veri.tarih
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IslerEkrani(merkez: Merkez, d: Durum, s: Santiye, ben: Kisi) {
    var blokId by remember(s.id) { mutableStateOf(s.bloklar.firstOrNull()?.id ?: "") }
    var secili by remember { mutableStateOf<Hucre?>(null) }
    val plan = remember(s, d.isler) { Kurallar.planla(s, d.isler) }
    val blok = s.blok(blokId) ?: s.bloklar.firstOrNull()
    val kalemler = s.kalemler.filter { !it.genel }
    val genel = s.kalemler.filter { it.genel }
    val yatay = rememberScrollState()

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
        val katEni = 58.dp
        val en: Dp = maxOf(58.dp, (maxWidth - katEni) / kalemler.size.coerceAtLeast(1))
        Column {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (s.bloklar.size > 1) s.bloklar.forEach { b -> FilterChip(b.id == blok?.id, { blokId = b.id }, { Text(b.ad) }) }
            }
            FlowRow(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Kurallar.Renk.entries.forEach { Renkli(it.zemin(), it.ad) }
            }
            Row {
                Box(Modifier.width(katEni))
                Row(Modifier.horizontalScroll(yatay)) {
                    kalemler.forEach {
                        Text(it.ad, Modifier.width(en).padding(2.dp), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }
            // En üst kat en üstte: ekrandaki sıra binanın kendisi gibi.
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(blok?.katlar?.reversed() ?: emptyList(), key = { it }) { kat ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Kurallar.katKisa(kat), Modifier.width(katEni), style = MaterialTheme.typography.labelLarge)
                        Row(Modifier.horizontalScroll(yatay)) {
                            kalemler.forEach { k ->
                                val h = Hucre(s.id, blok!!.id, kat, k.id)
                                if (Kurallar.hucreVar(k, kat)) Kutu(s, d, plan, h, en) { secili = h } else Box(Modifier.width(en).height(46.dp))
                            }
                        }
                    }
                }
                if (genel.isNotEmpty()) item {
                    Column(Modifier.padding(top = 16.dp)) {
                        Text("Sıraya bağlı olmayan işler", style = MaterialTheme.typography.titleSmall)
                        genel.forEach { k ->
                            val h = Hucre(s.id, Kurallar.GENEL, Kurallar.GENEL, k.id)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(k.ad, Modifier.weight(1f))
                                Kutu(s, d, plan, h, 110.dp) { secili = h }
                            }
                        }
                    }
                }
            }
        }
    }
    secili?.let { h -> IsPenceresi(merkez, d, s, ben, h, plan[h.id]) { secili = null } }
}

@Composable
private fun Kutu(s: Santiye, d: Durum, plan: Map<String, LocalDate>, h: Hucre, en: Dp, tikla: () -> Unit) {
    val r = Kurallar.renk(s, d.isler, plan, h, d.bugun)
    val i = d.isler[h.id]
    val alt = when (r) {
        Kurallar.Renk.BITTI -> tarih(i?.bitir ?: "")?.kisaYaz()
        Kurallar.Renk.KILITLI -> null
        else -> plan[h.id]?.kisaYaz()
    }
    Column(
        Modifier.width(en).height(46.dp).padding(1.5.dp).background(r.zemin(), RoundedCornerShape(5.dp)).border(InceCizgi, RoundedCornerShape(5.dp)).clickable(onClick = tikla),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(if (r == Kurallar.Renk.BITTI) "✓" else r.ad, color = KoyuYazi, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        if (alt != null) Text(alt, color = KoyuYazi, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
private fun IsPenceresi(merkez: Merkez, d: Durum, s: Santiye, ben: Kisi, h: Hucre, plan: LocalDate?, kapat: () -> Unit) {
    val mevcut = d.isler[h.id] ?: Is(h.id)
    var i by remember(h) { mutableStateOf(mevcut) }
    var yeniEkler by remember(h) { mutableStateOf(emptyList<Ek>()) }
    val bekledigi = Kurallar.bekledikleri(s, d.isler, h)
    val engel = Kurallar.geriAlmayiEngelleyen(s, d.isler, h)
    val yetkili = Kurallar.isDuzenlenir(ben, h)
    val kilitli = mevcut.durum == BOS && bekledigi.isNotEmpty()
    // Geçmişte bitmiş işi geri almak, o gün kilitliyse yalnız yöneticinin işidir.
    val eskiGun = mevcut.bitir.ifBlank { mevcut.basla }
    val geriAcik = eskiGun.isBlank() || Kurallar.gunAcik(s, ben, eskiGun, d.bugun, System.currentTimeMillis())

    fun kaydet(x: Is) { merkez.isKaydet(x, yeniEkler); kapat() }
    fun gunUygun(g: LocalDate?): String {
        val x = (g ?: d.bugun).let { if (it > d.bugun) d.bugun else it }
        return if (Kurallar.gunAcik(s, ben, x.toString(), d.bugun, System.currentTimeMillis())) x.toString() else d.bugun.toString()
    }

    AlertDialog(
        onDismissRequest = kapat,
        title = { Text(Kurallar.hucreAdi(s, h)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (kilitli) Uyari("Önce bitmesi gereken: " + bekledigi.joinToString(", ") { Kurallar.hucreAdi(s, it) })
                Satir("Durum", when (mevcut.durum) { BITTI -> "Bitti"; DEVAM -> "Devam ediyor"; else -> if (kilitli) "Kilitli" else "Başlanmadı" })
                if (plan != null) Satir("Planlanan bitiş", plan.gunYaz())
                if (imza(mevcut).isNotBlank()) Text(imza(mevcut), style = MaterialTheme.typography.labelSmall)
                if (ben.rol == Rol.YONETICI) TarihAlani("Bitişi elle planla", tarih(i.plan), temizle = true) { i = i.copy(plan = it?.toString() ?: "") }

                if (yetkili && !kilitli) {
                    if (mevcut.durum != BOS) TarihAlani("Başladı", tarih(i.basla)) { i = i.copy(basla = gunUygun(it)) }
                    if (mevcut.durum == BITTI) TarihAlani("Bitti", tarih(i.bitir)) { i = i.copy(bitir = gunUygun(it)) }
                    Alan("Not", i.not, tekSatir = false) { i = i.copy(not = it) }
                    EkSeridi(merkez, i.ekler) { e -> i = i.copy(ekler = i.ekler - e) }
                    EkDugmeleri(merkez) { e -> yeniEkler = yeniEkler + e; i = i.copy(ekler = i.ekler + e) }
                    when (mevcut.durum) {
                        BOS -> {
                            Button(onClick = { kaydet(i.copy(durum = DEVAM, basla = d.bugun.toString())) }, Modifier.fillMaxWidth()) { Text("Başladı") }
                            OutlinedButton(onClick = { kaydet(i.copy(durum = BITTI, basla = d.bugun.toString(), bitir = d.bugun.toString())) }, Modifier.fillMaxWidth()) { Text("Bitti") }
                        }
                        DEVAM -> Button(onClick = { kaydet(i.copy(durum = BITTI, bitir = d.bugun.toString())) }, Modifier.fillMaxWidth()) { Text("Bitti") }
                    }
                    if (mevcut.durum != BOS) {
                        if (engel.isNotEmpty()) Text("Geri almak için önce bunu geri al: " + Kurallar.hucreAdi(s, engel.first()), style = MaterialTheme.typography.bodySmall)
                        else if (geriAcik) TextButton(onClick = {
                            kaydet(if (mevcut.durum == BITTI) i.copy(durum = DEVAM, bitir = "") else i.copy(durum = BOS, basla = "", bitir = ""))
                        }) { Text(if (mevcut.durum == BITTI) "Bitmedi, geri al" else "Başlamadı, geri al") }
                        else Text("Bu işin günü kilitli, geri almayı yönetici yapabilir.", style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    if (mevcut.basla.isNotBlank()) Satir("Başladı", gunYaz(mevcut.basla))
                    if (mevcut.bitir.isNotBlank()) Satir("Bitti", gunYaz(mevcut.bitir))
                    if (mevcut.not.isNotBlank()) Text(mevcut.not)
                    EkSeridi(merkez, mevcut.ekler)
                    if (!yetkili && ben.rol == Rol.KULLANICI) Text("Bu iş senin kısmında değil.", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { if ((yetkili) && i != mevcut) TextButton(onClick = { kaydet(i) }) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = kapat) { Text("Kapat") } }
    )
}
