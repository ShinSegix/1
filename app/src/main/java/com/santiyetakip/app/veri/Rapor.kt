package com.santiyetakip.app.veri

import java.time.LocalDate

/** Ekranda ve PDF'te aynı içeriği göstermek için günlük raporun düz hâli. */
data class RaporBolumu(val baslik: String, val satirlar: List<String>)
data class GunlukRapor(
    val santiye: Santiye,
    val gun: LocalDate,
    val hava: String,
    val bolumler: List<RaporBolumu>,
    val ilerleme: List<String>,
    val ekler: List<Pair<Ek, String>>
) {
    val bos get() = bolumler.isEmpty() && ekler.isEmpty() && hava.isBlank()
}

data class Ozet(
    val toplam: Int, val biten: Int, val devam: Int, val geciken: Int, val sirada: Int, val kilitli: Int,
    val bloklar: List<Triple<String, Int, Int>>,
    val gecikenler: List<Pair<Kurallar.Hucre, LocalDate>>,
    val surenler: List<Kurallar.Hucre>
) {
    val yuzde get() = if (toplam == 0) 0 else biten * 100 / toplam
}

object Raporlar {
    fun satir(k: Kayit): String {
        val miktar = listOf(k.miktar, k.birim).filter { it.isNotBlank() }.joinToString(" ").takeIf { k.miktar.isNotBlank() }
        return listOfNotNull(k.metin.takeIf { it.isNotBlank() }, miktar, k.firma.takeIf { it.isNotBlank() }).joinToString(", ")
    }

    private fun sayi(m: String): Double? = m.trim().replace(",", ".").toDoubleOrNull()

    fun ozet(s: Santiye, isler: Map<String, Is>, bugun: LocalDate): Ozet {
        val plan = Kurallar.planla(s, isler)
        val hepsi = Kurallar.hucreler(s).map { it to Kurallar.renk(s, isler, plan, it, bugun) }
        fun say(r: Kurallar.Renk) = hepsi.count { it.second == r }
        return Ozet(
            hepsi.size, say(Kurallar.Renk.BITTI), say(Kurallar.Renk.DEVAM), say(Kurallar.Renk.GECIKTI),
            say(Kurallar.Renk.HAZIR), say(Kurallar.Renk.KILITLI),
            s.bloklar.map { b ->
                val x = hepsi.filter { it.first.blok == b.id }
                Triple(b.ad, x.count { it.second == Kurallar.Renk.BITTI }, x.size)
            },
            hepsi.filter { it.second == Kurallar.Renk.GECIKTI }.mapNotNull { (h, _) -> plan[h.id]?.let { h to it } }.sortedBy { it.second },
            hepsi.filter { isler[it.first.id]?.durum == DEVAM }.map { it.first }
        )
    }

    fun gunluk(s: Santiye, kayitlar: List<Kayit>, isler: Map<String, Is>, gun: LocalDate, bugun: LocalDate): GunlukRapor {
        val g = gun.toString()
        val oGun = kayitlar.filter { it.santiye == s.id && it.gun == g && !it.silindi }.sortedBy { if (it.saat == 0L) Long.MAX_VALUE else it.saat }
        val bolumler = mutableListOf<RaporBolumu>()
        val hucre = Kurallar.hucreler(s)
        val biten = hucre.filter { isler[it.id]?.let { i -> i.durum == BITTI && i.bitir == g } == true }
        val baslayan = hucre.filter { isler[it.id]?.let { i -> i.durum != BOS && i.basla == g && i.bitir != g } == true }

        Tur.entries.filter { it != Tur.HAVA }.forEach { t ->
            val x = oGun.filter { it.tur == t.name }
            if (x.isNotEmpty()) {
                val satirlar = x.map { satir(it).ifBlank { "Fotoğraf" } }.toMutableList()
                if ((t == Tur.PERSONEL || t == Tur.YEMEK) && x.size > 1) {
                    val toplam = x.mapNotNull { sayi(it.miktar) }.sum()
                    if (toplam > 0) satirlar += "Toplam: ${if (toplam % 1.0 == 0.0) toplam.toLong().toString() else toplam.toString().replace(".", ",")} kişi"
                }
                bolumler += RaporBolumu(t.raporBasligi, satirlar)
            }
        }
        if (biten.isNotEmpty()) bolumler.add(0, RaporBolumu("Bugün biten işler", biten.map { Kurallar.hucreAdi(s, it) }))
        if (baslayan.isNotEmpty()) bolumler.add(if (biten.isEmpty()) 0 else 1, RaporBolumu("Bugün başlayan işler", baslayan.map { Kurallar.hucreAdi(s, it) }))

        // Geçmiş günün raporuna bugünün ilerlemesi yazılmaz.
        val ilerleme = if (gun != bugun) emptyList() else ozet(s, isler, bugun).let { o ->
            listOf("Genel ilerleme: %${o.yuzde} (${o.toplam} işin ${o.biten} tanesi bitti)", "Devam eden: ${o.surenler.size}, geciken: ${o.geciken}") +
                o.gecikenler.take(10).map { (h, t) -> "Gecikti: ${Kurallar.hucreAdi(s, h)}, plan ${t.gunYaz()}" }
        }
        val ekler = oGun.flatMap { k -> k.ekler.map { it to (Tur.bul(k.tur).ad + (if (k.metin.isBlank()) "" else ": " + k.metin)) } } +
            (biten + baslayan).flatMap { h -> isler[h.id]!!.ekler.map { it to Kurallar.hucreAdi(s, h) } }
        return GunlukRapor(s, gun, oGun.filter { it.tur == Tur.HAVA.name }.joinToString(" · ") { satir(it) }, bolumler, ilerleme, ekler.distinctBy { it.first.id })
    }
}
