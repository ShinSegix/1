package com.santiyetakip.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.core.content.FileProvider
import com.santiyetakip.app.veri.Ek
import com.santiyetakip.app.veri.Merkez
import java.io.File
import java.io.IOException

object Dosyalar {
    private const val EN_UZUN = 1600
    private const val EN_BUYUK_PDF = 8L * 1024 * 1024

    fun uri(context: Context, dosya: File): Uri =
        FileProvider.getUriForFile(context, context.packageName + ".fileprovider", dosya)

    fun kameraDosyasi(context: Context): File {
        val klasor = File(context.cacheDir, "kamera").apply { mkdirs() }
        return File(klasor, "cekim_" + System.currentTimeMillis() + ".jpg")
    }

    /** Seçilen fotoğrafı küçültür ya da PDF'i kopyalar. Olmazsa kullanıcıya gösterilecek hatayı fırlatır. */
    @Throws(IOException::class)
    fun iceAl(context: Context, merkez: Merkez, kaynak: Uri): Ek {
        val tur = context.contentResolver.getType(kaynak) ?: "image/jpeg"
        val ek = Ek(merkez.yeniKimlik(), if (tur == "application/pdf") "application/pdf" else "image/jpeg")
        val hedef = merkez.ekDosyasi(ek)
        try {
            if (ek.pdf) {
                ac(context, kaynak).use { g -> hedef.outputStream().use { g.copyTo(it) } }
                if (hedef.length() > EN_BUYUK_PDF) throw IOException("PDF 8 MB'tan büyük, eklenemedi")
            } else kucult(context, kaynak, hedef)
        } catch (e: IOException) {
            hedef.delete()
            throw e
        }
        return ek
    }

    private fun ac(context: Context, uri: Uri) =
        context.contentResolver.openInputStream(uri) ?: throw IOException("Dosya açılamadı")

    private fun kucult(context: Context, kaynak: Uri, hedef: File) {
        val sinir = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ac(context, kaynak).use { BitmapFactory.decodeStream(it, null, sinir) }
        val uzun = maxOf(sinir.outWidth, sinir.outHeight)
        if (uzun <= 0) throw IOException("Fotoğraf okunamadı")
        var ornek = 1
        while (uzun / (ornek * 2) >= EN_UZUN) ornek *= 2
        val ham = ac(context, kaynak).use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = ornek })
        } ?: throw IOException("Fotoğraf okunamadı")
        val aci = ac(context, kaynak).use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }
        val olcek = minOf(1f, EN_UZUN.toFloat() / maxOf(ham.width, ham.height))
        val m = Matrix().apply { postScale(olcek, olcek); postRotate(aci) }
        val son = Bitmap.createBitmap(ham, 0, 0, ham.width, ham.height, m, true)
        hedef.outputStream().use { son.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        if (son !== ham) son.recycle()
        ham.recycle()
    }

    /** Ekranda ya da raporda göstermek için; PDF'in ilk sayfası resme çevrilir. */
    fun resim(dosya: File, ek: Ek, enUzun: Int): Bitmap? = try {
        if (ek.pdf) pdfIlkSayfa(dosya, enUzun) else {
            val sinir = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(dosya.path, sinir)
            var ornek = 1
            while (maxOf(sinir.outWidth, sinir.outHeight) / (ornek * 2) >= enUzun) ornek *= 2
            BitmapFactory.decodeFile(dosya.path, BitmapFactory.Options().apply { inSampleSize = ornek })
        }
    } catch (e: IOException) {
        null
    } catch (e: SecurityException) {   // şifreli PDF
        null
    }

    private fun pdfIlkSayfa(dosya: File, enUzun: Int): Bitmap? =
        ParcelFileDescriptor.open(dosya, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { r ->
                if (r.pageCount == 0) null else r.openPage(0).use { s ->
                    val o = enUzun.toFloat() / maxOf(s.width, s.height)
                    val b = Bitmap.createBitmap((s.width * o).toInt().coerceAtLeast(1), (s.height * o).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                    b.eraseColor(Color.WHITE)
                    s.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    b
                }
            }
        }

    fun goster(context: Context, dosya: File, ek: Ek) = baslat(
        context, Intent(Intent.ACTION_VIEW).setDataAndType(uri(context, dosya), ek.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    )

    fun paylas(context: Context, dosya: File, tur: String, konu: String) {
        val u = uri(context, dosya)
        val i = Intent(Intent.ACTION_SEND).setType(tur).putExtra(Intent.EXTRA_STREAM, u).putExtra(Intent.EXTRA_SUBJECT, konu)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        i.clipData = android.content.ClipData.newRawUri(konu, u)
        baslat(context, Intent.createChooser(i, "Raporu gönder"))
    }

    fun metinPaylas(context: Context, metin: String) =
        baslat(context, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, metin), "Daveti gönder"))

    private fun baslat(context: Context, i: Intent) {
        try {
            context.startActivity(i)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "Bunu açacak uygulama bulunamadı", Toast.LENGTH_LONG).show()
        }
    }
}
