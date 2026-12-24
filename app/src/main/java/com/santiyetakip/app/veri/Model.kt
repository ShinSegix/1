package com.santiyetakip.app.veri

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

enum class Rol(val ad: String) { YONETICI("Yönetici"), KULLANICI("Kullanıcı"), GOZLEMCI("Gözlemci") }

/** Fotoğraf ya da PDF. Dosyanın kendisi telefonda ve Drive'da durur, burada yalnız kimliği var. */
data class Ek(val id: String, val mime: String) {
    val pdf get() = mime == "application/pdf"
}

data class Kisi(
    val id: String,
    val ad: String,
    val rol: Rol,
    val kalemler: List<String> = emptyList(),
    val bloklar: List<String> = emptyList(),
    val aktif: Boolean = true,
    /** Kullanılmamış giriş kodunun son geçerlilik anı, yoksa 0 */
    val kodSonu: Long = 0
)

data class Kalem(
    val id: String,
    val ad: String,
    /** Bir katta kaç gün sürer; plan tarihi buradan hesaplanır */
    val sure: Int = 1,
    /** Aynı katta önce bitmesi gerekenler */
    val once: List<String> = emptyList(),
    /** Alt katta önce bitmesi gerekenler */
    val altKat: List<String> = emptyList(),
    /** Temel satırında da var mı */
    val temel: Boolean = false,
    /** Kata bağlı olmayan, hiç kilitlenmeyen iş */
    val genel: Boolean = false
)

/** katlar aşağıdan yukarıya sıralıdır: TEMEL, B2, B1, Z, N1, N2 ... */
data class Blok(val id: String, val ad: String, val katlar: List<String>)

data class Santiye(
    val id: String,
    val ad: String,
    val isAdi: String = "",
    val sef: String = "",
    val baslangic: String = "",
    val bloklar: List<Blok> = emptyList(),
    val kalemler: List<Kalem> = emptyList(),
    val acikGunler: Map<String, Long> = emptyMap()
) {
    fun kalem(id: String) = kalemler.firstOrNull { it.id == id }
    fun blok(id: String) = bloklar.firstOrNull { it.id == id }
}

const val BOS = "BOS"
const val DEVAM = "DEVAM"
const val BITTI = "BITTI"

data class Is(
    val id: String,
    val durum: String = BOS,
    val basla: String = "",
    val bitir: String = "",
    val not: String = "",
    val plan: String = "",
    val ekler: List<Ek> = emptyList(),
    val yapanAd: String = "",
    val saat: Long = 0
)

data class Kayit(
    val id: String,
    val santiye: String,
    val gun: String,
    val tur: String,
    val metin: String = "",
    val miktar: String = "",
    val birim: String = "",
    val firma: String = "",
    val ekler: List<Ek> = emptyList(),
    val giren: String = "",
    val girenAd: String = "",
    val saat: Long = 0,
    val duzeltenAd: String = "",
    val duzeltme: Long = 0,
    val silindi: Boolean = false
)

/** Günlük kayıt türleri ve formda hangi alanların görüneceği. */
enum class Tur(
    val ad: String,
    val raporBasligi: String,
    val metinAdi: String,
    val miktarAdi: String? = null,
    val birim: String = "",
    val birimSecilir: Boolean = false,
    val firmaAdi: String? = null
) {
    IS("Yapılan iş", "Yapılan işler", "Ne yapıldı?"),
    MALZEME("Gelen malzeme, irsaliye", "Gelen malzeme ve irsaliyeler", "Malzeme", "Miktar", birimSecilir = true, firmaAdi = "Nereden geldi?"),
    PERSONEL("Personel", "Şantiye personeli ve alt yükleniciler", "Ekip ve yaptığı iş", "Kişi sayısı", "kişi", firmaAdi = "Alt yüklenici"),
    MAKINE("Makine çalışması", "Makine çalışması", "Makine ve yaptığı iş", "Çalışma saati", "saat", firmaAdi = "Firma"),
    NAKLIYE("Nakliye", "Nakliye", "Malzeme ve gittiği yer", "Sefer sayısı", "sefer", firmaAdi = "Firma"),
    GIDEN("Giden malzeme", "Giden malzeme", "Malzeme", "Miktar", birimSecilir = true, firmaAdi = "Nereye gitti?"),
    YEMEK("Yemek", "Yemek yiyen personel", "Öğün", "Kişi sayısı", "kişi"),
    HAVA("Hava durumu", "Hava durumu", "Hava (güneşli, yağmurlu)", "Sıcaklık", "°C"),
    UYGUNSUZ("Uygun olmayan durum", "Uygun olmayan durumlar", "Durum ve alınan önlem"),
    ISTEK("Merkezden istek", "Merkezden istekler", "Ne isteniyor?");

    companion object {
        fun bul(ad: String) = entries.firstOrNull { it.name == ad } ?: IS
    }
}

val BIRIMLER = listOf("adet", "m³", "m²", "m", "ton", "kg", "torba", "paket", "palet")

/* ---------- JSON ---------- */

private fun JSONArray?.metinler(): List<String> =
    if (this == null) emptyList() else (0 until length()).map { getString(it) }

private fun <T> JSONArray?.cevir(f: (JSONObject) -> T): List<T> =
    if (this == null) emptyList() else (0 until length()).map { f(getJSONObject(it)) }

private fun List<Ek>.json() = JSONArray().also { d -> forEach { d.put(JSONObject().put("id", it.id).put("mime", it.mime)) } }
private fun JSONObject.ekler() = optJSONArray("ekler").cevir { Ek(it.getString("id"), it.getString("mime")) }

fun kisiOku(j: JSONObject) = Kisi(
    j.getString("id"), j.optString("ad"),
    Rol.entries.firstOrNull { it.name == j.optString("rol") } ?: Rol.GOZLEMCI,
    j.optJSONArray("kalemler").metinler(), j.optJSONArray("bloklar").metinler(),
    j.optBoolean("aktif", true), j.optLong("kodSonu")
)

fun Kisi.json(yeniKod: String? = null): JSONObject = JSONObject()
    .put("id", id).put("ad", ad).put("rol", rol.name)
    .put("kalemler", JSONArray(kalemler)).put("bloklar", JSONArray(bloklar)).put("aktif", aktif)
    .put("kodSonu", kodSonu)
    .also { if (yeniKod != null) it.put("yeniKod", yeniKod) }

fun santiyeOku(j: JSONObject): Santiye {
    val acik = j.optJSONObject("acikGunler")
    return Santiye(
        j.getString("id"), j.optString("ad"), j.optString("isAdi"), j.optString("sef"), j.optString("baslangic"),
        j.optJSONArray("bloklar").cevir { Blok(it.getString("id"), it.optString("ad"), it.optJSONArray("katlar").metinler()) },
        j.optJSONArray("kalemler").cevir {
            Kalem(
                it.getString("id"), it.optString("ad"), it.optInt("sure", 1),
                it.optJSONArray("once").metinler(), it.optJSONArray("altKat").metinler(),
                it.optBoolean("temel"), it.optBoolean("genel")
            )
        },
        acik?.keys()?.asSequence()?.associateWith { acik.optLong(it) } ?: emptyMap()
    )
}

fun Santiye.json(): JSONObject = JSONObject()
    .put("id", id).put("ad", ad).put("isAdi", isAdi).put("sef", sef).put("baslangic", baslangic)
    .put("bloklar", JSONArray().also { d ->
        bloklar.forEach { d.put(JSONObject().put("id", it.id).put("ad", it.ad).put("katlar", JSONArray(it.katlar))) }
    })
    .put("kalemler", JSONArray().also { d ->
        kalemler.forEach {
            d.put(
                JSONObject().put("id", it.id).put("ad", it.ad).put("sure", it.sure)
                    .put("once", JSONArray(it.once)).put("altKat", JSONArray(it.altKat))
                    .put("temel", it.temel).put("genel", it.genel)
            )
        }
    })
    .put("acikGunler", JSONObject().also { d -> acikGunler.forEach { (g, s) -> d.put(g, s) } })

fun isOku(j: JSONObject) = Is(
    j.getString("id"), j.optString("durum", BOS), j.optString("basla"), j.optString("bitir"),
    j.optString("not"), j.optString("plan"), j.ekler(), j.optString("yapanAd"), j.optLong("saat")
)

fun Is.json(): JSONObject = JSONObject()
    .put("id", id).put("durum", durum).put("basla", basla).put("bitir", bitir)
    .put("not", not).put("plan", plan).put("ekler", ekler.json()).put("yapanAd", yapanAd).put("saat", saat)

fun kayitOku(j: JSONObject) = Kayit(
    j.getString("id"), j.getString("santiye"), j.getString("gun"), j.getString("tur"),
    j.optString("metin"), j.optString("miktar"), j.optString("birim"), j.optString("firma"), j.ekler(),
    j.optString("giren"), j.optString("girenAd"), j.optLong("saat"),
    j.optString("duzeltenAd"), j.optLong("duzeltme"), j.optBoolean("silindi")
)

fun Kayit.json(): JSONObject = JSONObject()
    .put("id", id).put("santiye", santiye).put("gun", gun).put("tur", tur)
    .put("metin", metin).put("miktar", miktar).put("birim", birim).put("firma", firma).put("ekler", ekler.json())
    .put("giren", giren).put("girenAd", girenAd).put("saat", saat)
    .put("duzeltenAd", duzeltenAd).put("duzeltme", duzeltme).put("silindi", silindi)

fun tarih(gun: String): LocalDate? = runCatching { LocalDate.parse(gun) }.getOrNull()
