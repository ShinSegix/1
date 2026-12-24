package com.santiyetakip.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.santiyetakip.app.veri.Ek
import com.santiyetakip.app.veri.GunlukRapor
import com.santiyetakip.app.veri.uzunYaz
import java.io.File

/** Günlük raporu A4 PDF olarak yazar. */
object PdfRapor {
    private const val EN = 595
    private const val BOY = 842
    private const val KENAR = 36f
    private const val LACIVERT = 0xFF17324D.toInt()

    fun yaz(r: GunlukRapor, hedef: File, resim: (Ek) -> Bitmap?) {
        val belge = PdfDocument()
        try {
            Yazici(belge, r).apply {
                baslik()
                r.bolumler.forEach { bolum(it.baslik, it.satirlar) }
                if (r.bolumler.isEmpty()) bolum("Kayıt", listOf("Bu gün için kayıt girilmemiş."))
                if (r.ilerleme.isNotEmpty()) bolum("İş ilerlemesi", r.ilerleme)
                fotograflar(resim)
                bitir()
            }
            hedef.parentFile?.mkdirs()
            hedef.outputStream().use { belge.writeTo(it) }
        } finally {
            belge.close()
        }
    }

    private class Yazici(val belge: PdfDocument, val r: GunlukRapor) {
        private val normal = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10.5f; color = Color.BLACK }
        private val kalin = TextPaint(normal).apply { typeface = Typeface.DEFAULT_BOLD }
        private val buyuk = TextPaint(kalin).apply { textSize = 16f; color = Color.WHITE }
        private val kucuk = TextPaint(normal).apply { textSize = 8.5f; color = Color.DKGRAY }
        private val dolgu = Paint().apply { color = LACIVERT }
        private val acik = Paint().apply { color = 0xFFE8EEF4.toInt() }
        private var sayfaNo = 0
        private var sayfa: PdfDocument.Page? = null
        private lateinit var c: Canvas
        private var y = 0f
        private val genislik = EN - 2 * KENAR

        init { yeniSayfa() }

        private fun yeniSayfa() {
            sayfaBitir()
            sayfaNo++
            val s = belge.startPage(PdfDocument.PageInfo.Builder(EN, BOY, sayfaNo).create())
            sayfa = s
            c = s.canvas
            y = KENAR
        }

        private fun sayfaBitir() {
            sayfa?.let {
                c.drawText("${r.santiye.ad}, ${r.gun.uzunYaz()}", KENAR, BOY - 18f, kucuk)
                val no = "Sayfa $sayfaNo"
                c.drawText(no, EN - KENAR - kucuk.measureText(no), BOY - 18f, kucuk)
                belge.finishPage(it)
            }
            sayfa = null
        }

        fun bitir() = sayfaBitir()

        private fun yerAc(boy: Float) { if (y + boy > BOY - KENAR) yeniSayfa() }

        private fun yazi(metin: String, p: TextPaint, x: Float, en: Float): Float {
            val d = StaticLayout.Builder.obtain(metin, 0, metin.length, p, en.toInt()).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
            // Sayfaya sığmayan çok uzun metin satır satır bölünür.
            var ilk = 0
            while (ilk < d.lineCount) {
                yerAc((d.getLineBottom(ilk) - d.getLineTop(ilk)).toFloat())
                var son = ilk
                while (son + 1 < d.lineCount && y + d.getLineBottom(son + 1) - d.getLineTop(ilk) <= BOY - KENAR) son++
                val ust = d.getLineTop(ilk).toFloat()
                val alt = d.getLineBottom(son).toFloat()
                c.save()
                c.translate(x, y - ust)
                c.clipRect(0f, ust, en, alt)
                d.draw(c)
                c.restore()
                y += alt - ust
                ilk = son + 1
            }
            return y
        }

        fun baslik() {
            c.drawRect(KENAR, y, EN - KENAR, y + 34, dolgu)
            c.drawText("ŞANTİYE GÜNLÜK RAPORU", KENAR + 10, y + 23, buyuk)
            y += 44
            listOf(
                "İşin adı" to r.santiye.isAdi.ifBlank { r.santiye.ad },
                "Tarih" to r.gun.uzunYaz(),
                "Şantiye şefi" to r.santiye.sef,
                "Hava durumu" to r.hava
            ).filter { it.second.isNotBlank() }.forEach { (ad, deger) ->
                c.drawText(ad, KENAR, y + 10, kalin)
                yazi(deger, normal, KENAR + 90, genislik - 90)
                y += 3
            }
            y += 8
        }

        fun bolum(ad: String, satirlar: List<String>) {
            yerAc(46f)
            c.drawRect(KENAR, y, EN - KENAR, y + 18, acik)
            c.drawText(ad, KENAR + 6, y + 13, kalin)
            y += 23
            satirlar.forEach {
                yerAc(14f)
                c.drawText("•", KENAR + 4, y + 10, normal)
                yazi(it, normal, KENAR + 16, genislik - 16)
                y += 3
            }
            y += 8
        }

        fun fotograflar(resim: (Ek) -> Bitmap?) {
            if (r.ekler.isEmpty()) return
            val en = (genislik - 12) / 2
            val boy = 200f
            yerAc(boy + 60)
            c.drawRect(KENAR, y, EN - KENAR, y + 18, acik)
            c.drawText("Fotoğraflar ve irsaliyeler", KENAR + 6, y + 13, kalin)
            y += 26
            r.ekler.chunked(2).forEach { cift ->
                yerAc(boy + 30)
                cift.forEachIndexed { i, (ek, aciklama) ->
                    val x = KENAR + i * (en + 12)
                    c.drawRect(x, y, x + en, y + boy, acik)
                    val b = resim(ek)
                    if (b != null) {
                        val o = minOf(en / b.width, boy / b.height)
                        val w = b.width * o
                        val h = b.height * o
                        val sol = x + (en - w) / 2
                        val ust = y + (boy - h) / 2
                        c.drawBitmap(b, null, RectF(sol, ust, sol + w, ust + h), Paint(Paint.FILTER_BITMAP_FLAG))
                        b.recycle()
                    } else c.drawText(if (ek.pdf) "PDF açılamadı" else "Fotoğraf henüz indirilemedi", x + 10, y + 20, kucuk)
                    val kisa = android.text.TextUtils.ellipsize(aciklama, kucuk, en, android.text.TextUtils.TruncateAt.END).toString()
                    c.drawText(kisa, x, y + boy + 12, kucuk)
                }
                y += boy + 24
            }
        }
    }
}
