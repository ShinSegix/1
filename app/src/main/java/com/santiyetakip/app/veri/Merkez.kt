package com.santiyetakip.app.veri

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.Base64
import java.util.UUID

data class Durum(
    val yuklendi: Boolean = false,
    val ben: Kisi? = null,
    val adres: String = "",
    val santiyeler: List<Santiye> = emptyList(),
    val seciliId: String = "",
    val isler: Map<String, Is> = emptyMap(),
    val kayitlar: List<Kayit> = emptyList(),
    val kisiler: List<Kisi> = emptyList(),
    val bekleyen: Int = 0,
    val retler: List<Ret> = emptyList(),
    val sonEsitleme: Long = 0,
    val esitleniyor: Boolean = false,
    val baglantiHatasi: String? = null,
    /** Drive tarafının bildirdiği tarih; telefonun saati yanlış olsa da doğru gün kullanılır. */
    val bugun: LocalDate = istanbulBugun()
) {
    val santiye: Santiye? get() = santiyeler.firstOrNull { it.id == seciliId } ?: santiyeler.firstOrNull()
}

/**
 * Uygulamanın beyni. Her değişiklik önce telefona yazılır ve kuyruğa girer, ekran hemen
 * güncellenir. İnternet varsa hemen, yoksa bağlantı gelince Drive'a gönderilir.
 */
class Merkez(
    private val depo: Depo,
    val ekKlasoru: File,
    private val sunucuYap: (String) -> Sunucu = { Sunucu(it) },
    private val arkaplanIste: () -> Unit = {}
) {
    private val kapsam = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val kilit = Mutex()          // aynı anda tek eşitleme
    private val yazma = Any()            // depo ve bellek birlikte değişir
    private val _durum = MutableStateFlow(Durum())
    val durum: StateFlow<Durum> = _durum

    init {
        ekKlasoru.mkdirs()
        kapsam.launch { yenile() }
    }

    /* ---------- Telefondaki görünüm ---------- */

    /** Sunucudan gelen veriler + henüz gönderilmemiş değişiklikler. */
    fun yenile() = synchronized(yazma) {
        val kuyruk = depo.kuyruk()
        val ben = depo.ayar("ben")?.let { kisiOku(JSONObject(it)) }
        val santiyeler = LinkedHashMap<String, Santiye>()
        depo.nesneler("santiyeler").forEach { santiyeOku(JSONObject(it)).let { s -> santiyeler[s.id] = s } }
        val isler = HashMap<String, Is>()
        depo.nesneler("isler").forEach { isOku(JSONObject(it)).let { i -> isler[i.id] = i } }
        val kayitlar = LinkedHashMap<String, Kayit>()
        depo.nesneler("kayitlar").forEach { kayitOku(JSONObject(it)).let { k -> kayitlar[k.id] = k } }
        val kisiler = LinkedHashMap<String, Kisi>()
        depo.nesneler("kisiler").forEach { kisiOku(JSONObject(it)).let { k -> kisiler[k.id] = k } }

        kuyruk.forEach { b ->
            val i = JSONObject(b.veri)
            when (i.getString("tur")) {
                "kayit" -> kayitOku(i.getJSONObject("veri")).let { y ->
                    val e = kayitlar[y.id]
                    kayitlar[y.id] = if (e == null) y.copy(giren = ben?.id ?: "", girenAd = ben?.ad ?: "", saat = 0)
                    else y.copy(giren = e.giren, girenAd = e.girenAd, saat = e.saat, duzeltenAd = e.duzeltenAd, duzeltme = e.duzeltme)
                }
                "kayitSil" -> i.getString("id").let { id -> kayitlar[id]?.let { kayitlar[id] = it.copy(silindi = true) } }
                "is" -> isOku(i.getJSONObject("veri")).let { isler[it.id] = it.copy(yapanAd = ben?.ad ?: "", saat = 0) }
                "santiye" -> santiyeOku(i.getJSONObject("veri")).let { santiyeler[it.id] = it }
                "kisi" -> kisiOku(i.getJSONObject("veri")).let { kisiler[it.id] = it }
            }
        }
        val eski = _durum.value
        _durum.value = eski.copy(
            yuklendi = true, ben = ben, adres = depo.ayar("adres") ?: "",
            santiyeler = santiyeler.values.sortedBy { it.ad.lowercase(TR) },
            seciliId = depo.ayar("secili") ?: "",
            isler = isler, kayitlar = kayitlar.values.filter { !it.silindi },
            kisiler = kisiler.values.sortedBy { it.ad.lowercase(TR) },
            bekleyen = kuyruk.size + depo.ekKuyrugu().size, retler = depo.retler(),
            sonEsitleme = depo.ayar("son")?.toLongOrNull() ?: 0,
            bugun = guvenilirBugun()
        )
    }

    private fun guvenilirBugun(): LocalDate {
        // Sunucunun günü en son eşitlemede bilinir; sonradan geçen günler telefondan eklenir.
        val telefon = istanbulBugun()
        val fark = depo.ayar("gunFarki")?.toLongOrNull() ?: 0
        return telefon.plusDays(fark)
    }

    fun santiyeSec(id: String) { synchronized(yazma) { depo.ayarYaz("secili", id) }; yenile() }
    fun retKapat(no: Long) { synchronized(yazma) { depo.retSil(no) }; yenile() }

    /* ---------- Değişiklikler ---------- */

    private fun islem(tur: String, doldur: JSONObject.() -> Unit, ekler: List<BekleyenEk> = emptyList()) {
        synchronized(yazma) {
            ekler.forEach { depo.ekEkle(it) }
            depo.kuyrugaEkle(JSONObject().put("tur", tur).apply(doldur).toString())
        }
        yenile()
        esitleBaslat()
        arkaplanIste()
    }

    fun kayitKaydet(k: Kayit, yeniEkler: List<Ek>) =
        islem("kayit", { put("veri", k.json()) }, yeniEkler.filter { it in k.ekler }.map { BekleyenEk(it.id, "kayitlar", k.id, it.mime) })

    fun kayitSil(id: String) = islem("kayitSil", { put("id", id) })

    fun isKaydet(i: Is, yeniEkler: List<Ek>) =
        islem("is", { put("veri", i.json()) }, yeniEkler.filter { it in i.ekler }.map { BekleyenEk(it.id, "isler", i.id, it.mime) })

    fun santiyeKaydet(s: Santiye) = islem("santiye", { put("veri", s.json()) })
    fun gunAc(santiye: String, gun: String) = islem("gunAc", { put("santiye", santiye).put("gun", gun) })
    fun kisiKaydet(k: Kisi, yeniKod: String? = null) = islem("kisi", { put("veri", k.json(yeniKod)) })
    fun cihazCikar(kisi: String) = islem("cihazCikar", { put("id", kisi) })

    /* ---------- Giriş ve çıkış ---------- */

    /** Başarılıysa null, değilse kullanıcıya gösterilecek mesaj döner. */
    suspend fun giris(adres: String, kod: String, cihaz: String): String? = withContext(Dispatchers.IO) {
        try {
            val c = sunucuYap(adres).gonder(JSONObject().put("islem", "giris").put("kod", kod).put("cihaz", cihaz))
            synchronized(yazma) {
                val oncekiKisi = depo.ayar("sonKisi")
                val yeniKisi = c.getJSONObject("ben").getString("id")
                // Oturumu kapanan aynı kişi yeniden girerse gönderilmemiş kayıtları korunur.
                if (oncekiKisi != yeniKisi || depo.ayar("adres") != adres) depo.hepsiniSil()
                depo.ayarYaz("adres", adres)
                depo.ayarYaz("anahtar", c.getString("anahtar"))
                depo.ayarYaz("ben", c.getJSONObject("ben").toString())
                depo.ayarYaz("sonKisi", yeniKisi)
                depo.ayarYaz("surum", "0")
            }
            yenile()
            esitle()
            null
        } catch (e: SunucuHatasi) {
            e.message ?: "Giriş yapılamadı"
        } catch (e: IOException) {
            "Drive'a ulaşılamadı. İnternet bağlantını kontrol et."
        }
    }

    fun cikis() {
        synchronized(yazma) {
            depo.hepsiniSil()
            ekKlasoru.listFiles()?.forEach { it.delete() }
        }
        yenile()
    }

    /* ---------- Eşitleme ---------- */

    fun esitleBaslat() { kapsam.launch { esitle() } }

    /** Bekleyen kalmadıysa true. Arka plan görevi false alırsa sonra yeniden dener. */
    suspend fun esitle(): Boolean = withContext(Dispatchers.IO) {
        kilit.withLock {
            val anahtar = depo.ayar("anahtar") ?: return@withLock true
            val sunucu = sunucuYap(depo.ayar("adres") ?: return@withLock true)
            _durum.value = _durum.value.copy(esitleniyor = true)
            var hata: String? = null
            try {
                do { val devam = turAt(sunucu, anahtar) } while (devam)
                ekleriGonder(sunucu, anahtar)
            } catch (e: SunucuHatasi) {
                if (e.kod == "OTURUM") synchronized(yazma) {
                    depo.ayarYaz("anahtar", null)
                    depo.ayarYaz("ben", null)
                }
                hata = e.message
            } catch (e: IOException) {
                hata = "İnternet yok ya da Drive'a ulaşılamıyor"
            } finally {
                yenile()
                _durum.value = _durum.value.copy(esitleniyor = false, baglantiHatasi = hata)
            }
            hata == null && depo.kuyruk().isEmpty() && depo.ekKuyrugu().isEmpty()
        }
    }

    private fun turAt(sunucu: Sunucu, anahtar: String): Boolean {
        val parti = depo.kuyruk().take(100)
        val gonder = JSONArray()
        parti.forEach { gonder.put(JSONObject(it.veri).put("no", it.no)) }
        val c = sunucu.gonder(
            JSONObject().put("islem", "esitle").put("anahtar", anahtar)
                .put("surum", depo.ayar("surum")?.toLongOrNull() ?: 0).put("gonder", gonder)
        )
        synchronized(yazma) {
            tarih(c.optString("bugun"))?.let {
                depo.ayarYaz("gunFarki", (it.toEpochDay() - istanbulBugun().toEpochDay()).toString())
            }
            depo.ayarYaz("son", System.currentTimeMillis().toString())
            if (c.optBoolean("ayni")) return false
            listOf("santiyeler", "isler", "kayitlar").forEach { t -> depo.nesneYaz(t, c.optJSONArray(t).haritala()) }
            c.optJSONArray("kisiler")?.let { depo.tabloSil("kisiler"); depo.nesneYaz("kisiler", it.haritala()) }
            c.optJSONObject("ben")?.let { depo.ayarYaz("ben", it.toString()) }
            depo.ayarYaz("surum", c.getLong("surum").toString())
            val sonuclar = c.optJSONArray("sonuclar") ?: JSONArray()
            for (i in 0 until sonuclar.length()) {
                val s = sonuclar.getJSONObject(i)
                val no = s.getLong("no")
                if (!s.getBoolean("tamam")) parti.firstOrNull { it.no == no }?.let { reddet(it.veri, s.optString("mesaj")) }
                depo.kuyruktanSil(no)
            }
        }
        return depo.kuyruk().isNotEmpty()
    }

    private fun reddet(veri: String, mesaj: String) {
        depo.retEkle(veri, mesaj)
        // Reddedilen yeni kaydın fotoğrafları da gönderilmez.
        val sahip = JSONObject(veri).optJSONObject("veri")?.optString("id") ?: return
        depo.ekKuyrugu().filter { it.sahip == sahip }.forEach { depo.ekSil(it.id) }
    }

    private fun ekleriGonder(sunucu: Sunucu, anahtar: String) {
        for (ek in depo.ekKuyrugu()) {
            val dosya = ekDosyasi(Ek(ek.id, ek.mime))
            if (!dosya.exists()) { synchronized(yazma) { depo.ekSil(ek.id) }; continue }
            try {
                sunucu.gonder(
                    JSONObject().put("islem", "ekYukle").put("anahtar", anahtar).put("tablo", ek.tablo).put("sahip", ek.sahip)
                        .put("id", ek.id).put("mime", ek.mime).put("veri", Base64.getEncoder().encodeToString(dosya.readBytes()))
                )
            } catch (e: SunucuHatasi) {
                if (e.gecici || e.kod == "OTURUM" || e.kod == "ADRES") throw e
                synchronized(yazma) { depo.retEkle(JSONObject().put("tur", "ek").put("id", ek.id).toString(), e.message ?: "") }
            }
            synchronized(yazma) { depo.ekSil(ek.id) }
        }
    }

    private fun JSONArray?.haritala(): Map<String, String> =
        if (this == null) emptyMap() else (0 until length()).associate { getJSONObject(it).let { j -> j.getString("id") to j.toString() } }

    /* ---------- Fotoğraf ve PDF dosyaları ---------- */

    fun yeniKimlik(): String = UUID.randomUUID().toString()
    fun ekDosyasi(ek: Ek) = File(ekKlasoru, ek.id.filter { it.isLetterOrDigit() || it == '-' } + if (ek.pdf) ".pdf" else ".jpg")

    /** Dosya telefonda yoksa Drive'dan indirir. İndirilemezse null. */
    suspend fun ekGetir(ek: Ek): File? = withContext(Dispatchers.IO) {
        val dosya = ekDosyasi(ek)
        if (dosya.exists()) return@withContext dosya
        val anahtar = depo.ayar("anahtar") ?: return@withContext null
        try {
            val c = sunucuYap(depo.ayar("adres") ?: "").gonder(JSONObject().put("islem", "ekAl").put("anahtar", anahtar).put("id", ek.id))
            val gecici = File.createTempFile("inen", ".tmp", ekKlasoru)
            gecici.writeBytes(Base64.getDecoder().decode(c.getString("veri")))
            if (!gecici.renameTo(dosya)) gecici.delete()
            dosya.takeIf { it.exists() }
        } catch (e: IOException) {
            null
        } catch (e: SunucuHatasi) {
            null
        }
    }
}

/** Reddedilen değişikliği kullanıcının tanıyacağı bir cümleyle anlatır. */
fun Ret.ozet(d: Durum): String {
    val j = JSONObject(veri)
    val v = j.optJSONObject("veri")
    return when (j.optString("tur")) {
        "kayit" -> v?.let { kayitOku(it) }?.let { Tur.bul(it.tur).ad + ", " + gunYaz(it.gun) + ": " + Raporlar.satir(it) } ?: "Kayıt"
        "kayitSil" -> "Kayıt silme"
        "is" -> Kurallar.Hucre.coz(v?.optString("id") ?: "")?.let { h -> d.santiyeler.firstOrNull { it.id == h.santiye }?.let { Kurallar.hucreAdi(it, h) } } ?: "İş"
        "ek" -> "Fotoğraf"
        "santiye" -> "Şantiye ayarı"
        else -> "Kişi ayarı"
    }
}
