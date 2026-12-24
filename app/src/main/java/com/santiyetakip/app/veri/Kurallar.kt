package com.santiyetakip.app.veri

import java.time.LocalDate

/**
 * İş sırası, plan ve düzeltme süresi kuralları. Aynı kurallar Drive tarafında (Kod.gs)
 * yeniden denetlenir; buradakiler ekranda doğru rengi ve uyarıyı anında göstermek içindir.
 */
object Kurallar {
    const val GENEL = "GENEL"
    const val TEMEL = "TEMEL"
    const val DUZELTME_GUNU = 3L

    data class Hucre(val santiye: String, val blok: String, val kat: String, val kalem: String) {
        val id get() = "$santiye|$blok|$kat|$kalem"

        companion object {
            fun coz(id: String): Hucre? = id.split("|").takeIf { it.size == 4 }?.let { Hucre(it[0], it[1], it[2], it[3]) }
        }
    }

    enum class Renk(val ad: String) {
        BITTI("Bitti"), DEVAM("Devam"), GECIKTI("Gecikti"), KILITLI("Kilitli"), HAZIR("Sırada")
    }

    fun hucreVar(k: Kalem, kat: String) = when {
        k.genel -> kat == GENEL
        kat == GENEL -> false
        else -> kat != TEMEL || k.temel
    }

    fun katAdi(kat: String): String = when {
        kat == TEMEL -> "Temel"
        kat == "Z" -> "Zemin kat"
        kat == GENEL -> "Genel"
        kat.startsWith("B") -> kat.drop(1) + ". bodrum"
        else -> kat.drop(1) + ". kat"
    }

    fun katKisa(kat: String): String = when {
        kat == TEMEL -> "Temel"
        kat == "Z" -> "Zemin"
        kat.startsWith("B") -> kat.drop(1) + ".bod"
        else -> kat.drop(1) + ".kat"
    }

    /** Aşağıdan yukarıya kat listesi. */
    fun katlar(bodrum: Int, zemin: Boolean, normal: Int, temel: Boolean): List<String> = buildList {
        if (temel) add(TEMEL)
        for (i in bodrum downTo 1) add("B$i")
        if (zemin) add("Z")
        for (i in 1..normal) add("N$i")
    }

    fun hucreler(s: Santiye): List<Hucre> = buildList {
        for (b in s.bloklar) for (kat in b.katlar) for (k in s.kalemler)
            if (hucreVar(k, kat)) add(Hucre(s.id, b.id, kat, k.id))
        for (k in s.kalemler) if (k.genel) add(Hucre(s.id, GENEL, GENEL, k.id))
    }

    fun onculler(s: Santiye, h: Hucre): List<Hucre> {
        val kalem = s.kalem(h.kalem) ?: return emptyList()
        if (kalem.genel) return emptyList()
        val blok = s.blok(h.blok) ?: return emptyList()
        val liste = mutableListOf<Hucre>()
        kalem.once.forEach { o -> s.kalem(o)?.let { if (hucreVar(it, h.kat)) liste += h.copy(kalem = o) } }
        val sira = blok.katlar.indexOf(h.kat)
        if (sira > 0) {
            val alt = blok.katlar[sira - 1]
            kalem.altKat.forEach { o -> s.kalem(o)?.let { if (hucreVar(it, alt)) liste += h.copy(kat = alt, kalem = o) } }
        }
        return liste
    }

    fun ardillar(s: Santiye, h: Hucre): List<Hucre> {
        val blok = s.blok(h.blok) ?: return emptyList()
        val sira = blok.katlar.indexOf(h.kat)
        val ust = blok.katlar.getOrNull(sira + 1)?.takeIf { sira >= 0 }
        val liste = mutableListOf<Hucre>()
        s.kalemler.filter { !it.genel }.forEach { k ->
            if (h.kalem in k.once && hucreVar(k, h.kat)) liste += h.copy(kalem = k.id)
            if (ust != null && h.kalem in k.altKat && hucreVar(k, ust)) liste += h.copy(kat = ust, kalem = k.id)
        }
        return liste
    }

    fun hucreAdi(s: Santiye, h: Hucre): String {
        val kalem = s.kalem(h.kalem)?.ad ?: h.kalem
        if (h.kat == GENEL) return kalem
        val blok = if (s.bloklar.size > 1) (s.blok(h.blok)?.ad ?: "") + " " else ""
        return blok + katAdi(h.kat) + " " + kalem.lowercase(TR)
    }

    /** Bu iş için önce bitmesi gereken, henüz bitmemiş işler. */
    fun bekledikleri(s: Santiye, isler: Map<String, Is>, h: Hucre): List<Hucre> =
        onculler(s, h).filter { isler[it.id]?.durum != BITTI }

    /** Geri almadan önce geri alınması gerekenler. */
    fun geriAlmayiEngelleyen(s: Santiye, isler: Map<String, Is>, h: Hucre): List<Hucre> =
        if (isler[h.id]?.durum != BITTI) emptyList()
        else ardillar(s, h).filter { (isler[it.id]?.durum ?: BOS) != BOS }

    /**
     * Planlanan bitiş tarihleri: başlangıç tarihi, kalem süreleri ve iş sırasından hesaplanır.
     * Yönetici bir kutucuğa elle tarih verdiyse o kullanılır, sonrakiler ondan devam eder.
     */
    fun planla(s: Santiye, isler: Map<String, Is>): Map<String, LocalDate> {
        val ilk = tarih(s.baslangic)
        val sonuc = HashMap<String, LocalDate>()
        val yolda = HashSet<String>()
        fun hesapla(h: Hucre): LocalDate? {
            sonuc[h.id]?.let { return it }
            if (!yolda.add(h.id)) return null
            val elle = isler[h.id]?.plan?.let(::tarih)
            val kalem = s.kalem(h.kalem)
            val bitis = elle ?: if (ilk == null || kalem == null || kalem.genel) null else {
                val oncekiler = onculler(s, h).mapNotNull { hesapla(it) }
                val basla = oncekiler.maxOrNull()?.plusDays(1)?.let { if (it < ilk) ilk else it } ?: ilk
                basla.plusDays(kalem.sure.coerceAtLeast(1) - 1L)
            }
            if (bitis != null) sonuc[h.id] = bitis
            return bitis
        }
        // Aşağıdan yukarıya gidilir; böylece yüksek bloklarda derin özyineleme olmaz.
        hucreler(s).forEach { hesapla(it) }
        return sonuc
    }

    fun renk(s: Santiye, isler: Map<String, Is>, plan: Map<String, LocalDate>, h: Hucre, bugun: LocalDate): Renk {
        val durum = isler[h.id]?.durum ?: BOS
        if (durum == BITTI) return Renk.BITTI
        val gec = plan[h.id]?.let { it < bugun } == true
        if (durum == DEVAM) return if (gec) Renk.GECIKTI else Renk.DEVAM
        if (bekledikleri(s, isler, h).isNotEmpty()) return Renk.KILITLI
        return if (gec) Renk.GECIKTI else Renk.HAZIR
    }

    fun donguVar(kalemler: List<Kalem>): Boolean {
        val harita = kalemler.associateBy { it.id }
        val durum = HashMap<String, Int>()
        fun gez(id: String): Boolean {
            val k = harita[id] ?: return false
            when (durum[id]) { 2 -> return false; 1 -> return true }
            durum[id] = 1
            val dongu = k.once.any { gez(it) }
            durum[id] = 2
            return dongu
        }
        return kalemler.any { gez(it.id) }
    }

    fun gunAcik(s: Santiye?, ben: Kisi, gun: String, bugun: LocalDate, simdi: Long): Boolean {
        val g = tarih(gun) ?: return false
        if (g > bugun || ben.rol == Rol.GOZLEMCI) return false
        if (ben.rol == Rol.YONETICI) return true
        return g >= bugun.minusDays(DUZELTME_GUNU) || (s?.acikGunler?.get(gun) ?: 0) > simdi
    }

    fun kayitDuzenlenir(s: Santiye?, ben: Kisi, k: Kayit, bugun: LocalDate, simdi: Long) =
        gunAcik(s, ben, k.gun, bugun, simdi) && (ben.rol == Rol.YONETICI || k.giren == ben.id)

    fun isDuzenlenir(ben: Kisi, h: Hucre): Boolean = when (ben.rol) {
        Rol.YONETICI -> true
        Rol.GOZLEMCI -> false
        Rol.KULLANICI -> h.kalem in ben.kalemler && (h.kat == GENEL || ben.bloklar.isEmpty() || h.blok in ben.bloklar)
    }

    /** Yeni şantiye için başlangıç şablonu. Hepsi ayarlardan değiştirilebilir. */
    val ORNEK_KALEMLER = listOf(
        Kalem("kalip", "Kalıp", 4, emptyList(), listOf("beton"), temel = true),
        Kalem("demir", "Demir", 2, listOf("kalip"), temel = true),
        Kalem("beton", "Beton", 1, listOf("demir"), temel = true),
        Kalem("duvar", "Duvar", 5, listOf("beton")),
        Kalem("siva", "Sıva", 5, listOf("duvar")),
        Kalem("cevre", "Çevre düzeni", 30, genel = true)
    )
}
