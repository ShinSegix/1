package com.santiyetakip.app.ui

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.santiyetakip.app.Dosyalar
import com.santiyetakip.app.veri.Ek
import com.santiyetakip.app.veri.Merkez
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

private sealed interface Gorsel {
    data object Bekliyor : Gorsel
    data object Yok : Gorsel
    data class Var(val resim: Bitmap, val dosya: File) : Gorsel
}

/** Küçük resimler; dokununca tam boy açılır. Telefonda yoksa Drive'dan iner. */
@Composable
fun EkSeridi(merkez: Merkez, ekler: List<Ek>, sil: ((Ek) -> Unit)? = null) {
    if (ekler.isEmpty()) return
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ekler.forEach { ek ->
            val g by produceState<Gorsel>(Gorsel.Bekliyor, ek.id) {
                val dosya = merkez.ekGetir(ek)
                val b = dosya?.let { withContext(Dispatchers.IO) { Dosyalar.resim(it, ek, 300) } }
                value = if (dosya != null && b != null) Gorsel.Var(b, dosya) else Gorsel.Yok
            }
            Box(
                Modifier.size(92.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { (g as? Gorsel.Var)?.let { Dosyalar.goster(context, it.dosya, ek) } },
                contentAlignment = Alignment.Center
            ) {
                when (val x = g) {
                    Gorsel.Bekliyor -> CircularProgressIndicator(Modifier.size(24.dp))
                    Gorsel.Yok -> Text(if (ek.pdf) "PDF\nhenüz yok" else "Henüz\nyüklenmedi", style = MaterialTheme.typography.labelSmall)
                    is Gorsel.Var -> Image(x.resim.asImageBitmap(), if (ek.pdf) "İrsaliye PDF" else "Fotoğraf", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                if (sil != null) IconButton(
                    onClick = { sil(ek) },
                    Modifier.align(Alignment.TopEnd).size(32.dp).background(Color(0x99000000), RoundedCornerShape(16.dp))
                ) { Icon(Icons.Default.Close, "Fotoğrafı çıkar", tint = Color.White) }
            }
        }
    }
}

@Composable
fun EkDugmeleri(merkez: Merkez, eklendi: (Ek) -> Unit) {
    val context = LocalContext.current
    val kapsam = rememberCoroutineScope()
    // Kamera açıkken Android uygulamayı kapatabilir; yol bu yüzden saklanır.
    var cekim by rememberSaveable { mutableStateOf<String?>(null) }

    fun al(uriler: List<Uri>, sonra: () -> Unit = {}) {
        kapsam.launch {
            uriler.forEach { u ->
                try {
                    eklendi(withContext(Dispatchers.IO) { Dosyalar.iceAl(context, merkez, u) })
                } catch (e: IOException) {
                    Toast.makeText(context, e.message ?: "Dosya eklenemedi", Toast.LENGTH_LONG).show()
                }
            }
            sonra()
        }
    }

    val kamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { tamam ->
        val dosya = cekim?.let { File(it) }
        if (tamam && dosya != null) al(listOf(Dosyalar.uri(context, dosya))) { dosya.delete() }
        cekim = null
    }
    val galeri = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { al(it) }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) al(listOf(u)) }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = {
            val d = Dosyalar.kameraDosyasi(context)
            cekim = d.path
            try {
                kamera.launch(Dosyalar.uri(context, d))
            } catch (e: android.content.ActivityNotFoundException) {
                Toast.makeText(context, "Kamera uygulaması bulunamadı", Toast.LENGTH_LONG).show()
            }
        }, Modifier.weight(1f)) { Text("Çek") }
        OutlinedButton(onClick = { galeri.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.weight(1f)) { Text("Galeri") }
        OutlinedButton(onClick = { pdf.launch(arrayOf("application/pdf")) }, Modifier.weight(1f)) { Text("PDF") }
    }
}
