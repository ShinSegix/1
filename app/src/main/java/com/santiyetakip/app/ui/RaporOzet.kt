package com.santiyetakip.app.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.santiyetakip.app.Dosyalar
import com.santiyetakip.app.PdfRapor
import com.santiyetakip.app.veri.Durum
import com.santiyetakip.app.veri.Kurallar
import com.santiyetakip.app.veri.Merkez
import com.santiyetakip.app.veri.Raporlar
import com.santiyetakip.app.veri.Santiye
import com.santiyetakip.app.veri.gunYaz
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.LocalDate

@Composable
fun RaporEkrani(merkez: Merkez, d: Durum, s: Santiye, gun: LocalDate, gunSec: (LocalDate) -> Unit) {
    val r = remember(s, d.kayitlar, d.isler, gun, d.bugun) { Raporlar.gunluk(s, d.kayitlar, d.isler, gun, d.bugun) }
    Column(Modifier.fillMaxSize()) {
        GunSecici(gun, d.bugun, gunSec)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { PdfDugmesi(merkez, d, s, gun) }
            if (r.bos) item { Text("Bu gün için kayıt girilmemiş.") }
            if (r.hava.isNotBlank()) item { Bolme("Hava durumu") { Text(r.hava) } }
            r.bolumler.forEach { b -> item { Bolme(b.baslik) { b.satirlar.forEach { Text("• $it") } } } }
            if (r.ekler.isNotEmpty()) item { Bolme("Fotoğraflar ve irsaliyeler") { EkSeridi(merkez, r.ekler.map { it.first }) } }
            if (r.ilerleme.isNotEmpty()) item { Bolme("İş ilerlemesi") { r.ilerleme.forEach { Text(it) } } }
        }
    }
}

/** PDF'i hazırlar ve WhatsApp, mail gibi istenen uygulamayla göndermek için paylaşım penceresini açar. */
@Composable
fun PdfDugmesi(merkez: Merkez, d: Durum, s: Santiye, gun: LocalDate) {
    val context = LocalContext.current
    val kapsam = rememberCoroutineScope()
    var hazirlaniyor by remember { mutableStateOf(false) }
    Button(onClick = {
        hazirlaniyor = true
        kapsam.launch {
            try {
                val r = Raporlar.gunluk(s, d.kayitlar, d.isler, gun, d.bugun)
                r.ekler.forEach { merkez.ekGetir(it.first) }
                val ad = s.ad.map { if (it.isLetterOrDigit()) it else '_' }.joinToString("")
                val dosya = File(File(context.cacheDir, "raporlar"), "${gun}_${ad}_Gunluk_Rapor.pdf")
                withContext(Dispatchers.IO) {
                    PdfRapor.yaz(r, dosya) { ek -> merkez.ekDosyasi(ek).takeIf { it.exists() }?.let { Dosyalar.resim(it, ek, 1000) } }
                }
                Dosyalar.paylas(context, dosya, "application/pdf", "${s.ad} günlük rapor, ${gun.gunYaz()}")
            } catch (e: IOException) {
                Toast.makeText(context, "PDF hazırlanamadı: " + e.message, Toast.LENGTH_LONG).show()
            } finally {
                hazirlaniyor = false
            }
        }
    }, Modifier.fillMaxWidth(), enabled = !hazirlaniyor) { Text(if (hazirlaniyor) "PDF hazırlanıyor" else "PDF olarak gönder") }
}

@Composable
fun OzetEkrani(merkez: Merkez, d: Durum, s: Santiye) {
    val o = remember(s, d.isler, d.bugun) { Raporlar.ozet(s, d.isler, d.bugun) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Bolme("Genel ilerleme") {
                Text("%${o.yuzde}", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                LinearProgressIndicator(progress = { o.yuzde / 100f }, Modifier.fillMaxWidth().height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Sayac("Biten", o.biten); Sayac("Devam", o.surenler.size); Sayac("Geciken", o.geciken); Sayac("Sırada", o.sirada); Sayac("Kilitli", o.kilitli)
                }
            }
        }
        item {
            Bolme("Bloklar") {
                o.bloklar.forEach { (ad, biten, toplam) ->
                    Satir(ad, "$biten / $toplam iş")
                    LinearProgressIndicator(progress = { if (toplam == 0) 0f else biten.toFloat() / toplam }, Modifier.fillMaxWidth())
                }
            }
        }
        item {
            Bolme("Geciken işler") {
                if (o.gecikenler.isEmpty()) Text("Geciken iş yok.")
                o.gecikenler.take(20).forEach { (h, t) -> Satir(Kurallar.hucreAdi(s, h), "plan ${t.gunYaz()}") }
                if (o.gecikenler.size > 20) Text("ve ${o.gecikenler.size - 20} iş daha")
            }
        }
        item {
            Bolme("Devam eden işler") {
                if (o.surenler.isEmpty()) Text("Şu an süren iş işaretlenmemiş.")
                o.surenler.take(20).forEach { Text("• " + Kurallar.hucreAdi(s, it)) }
            }
        }
        item { Bolme("Bugünün raporu") { PdfDugmesi(merkez, d, s, d.bugun) } }
    }
}

@Composable
private fun Sayac(ad: String, n: Int) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(n.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    Text(ad, style = MaterialTheme.typography.labelSmall)
}
