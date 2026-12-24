package com.santiyetakip.app.ui

import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.santiyetakip.app.Uygulama
import com.santiyetakip.app.veri.Davet
import com.santiyetakip.app.veri.Durum
import com.santiyetakip.app.veri.Kisi
import com.santiyetakip.app.veri.Merkez
import com.santiyetakip.app.veri.Rol
import com.santiyetakip.app.veri.ozet
import com.santiyetakip.app.veri.tarih
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AnaEkran : ComponentActivity() {
    private var yoklama: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Üst çubuk açık temada lacivert, koyu temada turuncu; saat ve pil simgeleri ona göre.
        val gece = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        enableEdgeToEdge(statusBarStyle = if (gece) SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT) else SystemBarStyle.dark(Color.TRANSPARENT))
        val merkez = (application as Uygulama).merkez
        setContent { Tema { Surface(Modifier.fillMaxSize()) { Kok(merkez) } } }
    }

    /** Uygulama açıkken diğer telefonlardaki değişiklikler 30 saniyede bir sorulur. */
    override fun onStart() {
        super.onStart()
        val merkez = (application as Uygulama).merkez
        yoklama = CoroutineScope(Dispatchers.Default).launch {
            while (isActive) {
                merkez.esitle()
                delay(30_000)
            }
        }
    }

    override fun onStop() {
        yoklama?.cancel()
        super.onStop()
    }
}

@Composable
private fun Kok(merkez: Merkez) {
    val d by merkez.durum.collectAsState()
    val ben = d.ben
    when {
        !d.yuklendi -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        ben == null -> GirisEkrani(merkez, d)
        else -> AnaDuzen(merkez, d, ben)
    }
}

@Composable
private fun GirisEkrani(merkez: Merkez, d: Durum) {
    var davet by rememberSaveable { mutableStateOf("") }
    var hata by remember { mutableStateOf<String?>(null) }
    var giriyor by remember { mutableStateOf(false) }
    val kapsam = rememberCoroutineScope()
    val adres = Davet.adres(davet) ?: d.adres.ifBlank { null }
    val kod = Davet.kod(davet)
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Şantiye Takip", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Text("Sana gelen davet mesajının tamamını kopyalayıp aşağıya yapıştır.")
        OutlinedTextField(davet, { davet = it; hata = null }, Modifier.fillMaxWidth(), label = { Text("Davet mesajı") }, minLines = 4, maxLines = 8)
        if (davet.isNotBlank()) {
            if (adres == null) Text("Mesajda uygulama adresi bulunamadı.")
            if (kod == null) Text("Mesajda giriş kodu bulunamadı.")
        }
        (hata ?: d.baglantiHatasi)?.let { Uyari(it) }
        if (d.bekleyen > 0) Text("Gönderilmemiş ${d.bekleyen} kaydın duruyor. Aynı kişi olarak girersen kaybolmaz.")
        Button(onClick = {
            giriyor = true
            kapsam.launch {
                hata = merkez.giris(adres!!, kod!!, Build.MANUFACTURER + " " + Build.MODEL)
                giriyor = false
            }
        }, Modifier.fillMaxWidth(), enabled = adres != null && kod != null && !giriyor) { Text(if (giriyor) "Giriliyor" else "Gir") }
    }
}

private enum class Sekme(val ad: String, val simge: ImageVector) {
    OZET("Özet", Icons.Default.Home),
    BUGUN("Günlük", Icons.AutoMirrored.Filled.List),
    ISLER("İşler", Icons.Default.CheckCircle),
    RAPOR("Rapor", Icons.Default.DateRange),
    AYAR("Ayarlar", Icons.Default.Settings)
}

@Composable
private fun AnaDuzen(merkez: Merkez, d: Durum, ben: Kisi) {
    val sekmeler = if (ben.rol == Rol.GOZLEMCI) Sekme.entries - Sekme.BUGUN else Sekme.entries.toList()
    var sekme by rememberSaveable { mutableStateOf(if (ben.rol == Rol.GOZLEMCI) Sekme.OZET else Sekme.BUGUN) }
    if (sekme !in sekmeler) sekme = Sekme.OZET
    // Boşsa bugün gösterilir; böylece gece yarısından sonra kendiliğinden yeni güne geçer.
    var seciliGun by rememberSaveable { mutableStateOf("") }
    val gun = tarih(seciliGun)?.takeIf { it < d.bugun } ?: d.bugun
    val s = d.santiye

    Scaffold(
        topBar = { UstCubuk(merkez, d) },
        bottomBar = {
            NavigationBar {
                sekmeler.forEach { x ->
                    NavigationBarItem(sekme == x, { sekme = x }, { Icon(x.simge, null) }, label = { Text(x.ad) })
                }
            }
        }
    ) { bosluk ->
        Column(Modifier.fillMaxSize().padding(bosluk).imePadding()) {
            d.retler.firstOrNull()?.let { r ->
                Uyari("Kaydedilemedi: ${r.ozet(d)}. ${r.mesaj}", Modifier.padding(8.dp), "Tamam") { merkez.retKapat(r.no) }
            }
            if (sekme == Sekme.AYAR) AyarlarEkrani(merkez, d, ben)
            else if (s == null) Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (ben.rol == Rol.YONETICI) {
                        Text("Önce şantiyeni tanımla: bloklar, katlar ve iş kalemleri.")
                        Button(onClick = { sekme = Sekme.AYAR }) { Text("Şantiye ekle") }
                    } else Text("Yönetici henüz şantiye tanımlamadı.")
                }
            }
            else when (sekme) {
                Sekme.OZET -> OzetEkrani(merkez, d, s)
                Sekme.BUGUN -> BugunEkrani(merkez, d, s, ben, gun) { seciliGun = if (it == d.bugun) "" else it.toString() }
                Sekme.ISLER -> IslerEkrani(merkez, d, s, ben)
                Sekme.RAPOR -> RaporEkrani(merkez, d, s, gun) { seciliGun = if (it == d.bugun) "" else it.toString() }
                Sekme.AYAR -> Unit
            }
        }
    }
}

@Composable
private fun UstCubuk(merkez: Merkez, d: Durum) {
    var menu by remember { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
        Row(Modifier.fillMaxWidth().ustBosluk().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Box {
                    if (d.santiyeler.size > 1) TextButton(onClick = { menu = true }) {
                        Text((d.santiye?.ad ?: "") + " ▾", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleLarge)
                    } else Text(d.santiye?.ad ?: "Şantiye Takip", style = MaterialTheme.typography.titleLarge)
                    DropdownMenu(menu, { menu = false }) {
                        d.santiyeler.forEach { x -> DropdownMenuItem({ Text(x.ad) }, { menu = false; merkez.santiyeSec(x.id) }) }
                    }
                }
                val yazi = when {
                    d.baglantiHatasi != null && d.bekleyen > 0 -> "${d.baglantiHatasi}. ${d.bekleyen} kayıt telefonda bekliyor."
                    d.baglantiHatasi != null -> d.baglantiHatasi
                    d.bekleyen > 0 -> "${d.bekleyen} kayıt gönderiliyor"
                    else -> "Güncel"
                }
                Text(yazi, style = MaterialTheme.typography.bodySmall)
            }
            if (d.esitleniyor) CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), color = MaterialTheme.colorScheme.onPrimary)
            else IconButton(onClick = { merkez.esitleBaslat() }) { Icon(Icons.Default.Refresh, "Şimdi güncelle") }
        }
    }
}
