package com.santiyetakip.app.veri

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

val TR: Locale = Locale.forLanguageTag("tr-TR")
val ISTANBUL: ZoneId = ZoneId.of("Europe/Istanbul")
private val GUN = DateTimeFormatter.ofPattern("dd.MM.yyyy", TR)
private val UZUN = DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", TR)
private val KISA = DateTimeFormatter.ofPattern("d MMM", TR)
private val SAAT = DateTimeFormatter.ofPattern("HH:mm", TR)
private val GUN_SAAT = DateTimeFormatter.ofPattern("d MMM HH:mm", TR)

fun LocalDate.kisaYaz(): String = format(KISA)
fun LocalDate.gunYaz(): String = format(GUN)
fun LocalDate.uzunYaz(): String = format(UZUN)
fun gunYaz(gun: String): String = tarih(gun)?.gunYaz() ?: ""
fun istanbulBugun(): LocalDate = LocalDate.now(ISTANBUL)

private fun an(ms: Long) = Instant.ofEpochMilli(ms).atZone(ISTANBUL)
fun saatYaz(ms: Long): String = if (ms <= 0) "" else an(ms).format(SAAT)

/** Kayıt o gün girildiyse yalnız saat, başka gün girildiyse gün de yazar. */
fun imza(k: Kayit): String {
    val giris = if (k.saat <= 0) "gönderilmeyi bekliyor"
    else if (an(k.saat).toLocalDate().toString() == k.gun) an(k.saat).format(SAAT)
    else an(k.saat).format(GUN_SAAT)
    val temel = (if (k.girenAd.isBlank()) "" else k.girenAd + ", ") + giris
    return if (k.duzeltenAd.isBlank()) temel else temel + " · düzelten " + k.duzeltenAd + ", " + an(k.duzeltme).format(GUN_SAAT)
}

fun imza(i: Is): String = if (i.yapanAd.isBlank()) "" else i.yapanAd + (if (i.saat > 0) ", " + an(i.saat).format(GUN_SAAT) else "")

/** Davet mesajı: karşı taraf mesajın tamamını uygulamaya yapıştırır. */
object Davet {
    private val ADRES = Regex("https://script\\.google\\.com/(?:a/macros/[A-Za-z0-9.-]+|macros)/s/[A-Za-z0-9_-]+/exec")
    private val KOD = Regex("KOD\\s*:?\\s*([A-Z0-9]{4}(?:-?[A-Z0-9]{4}){2,3})")
    private const val HARFLER = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun adres(metin: String): String? = ADRES.find(metin)?.value
    fun kod(metin: String): String? {
        val buyuk = metin.replace(ADRES, " ").uppercase(Locale.ROOT)
        val bulunan = KOD.find(buyuk)?.groupValues?.get(1)
            ?: Regex("(?<![A-Z0-9])[A-Z0-9]{4}-?[A-Z0-9]{4}-?[A-Z0-9]{4}(?![A-Z0-9])").find(buyuk)?.value
        return bulunan?.replace("-", "")
    }

    fun yeniKod(): String {
        val r = java.security.SecureRandom()
        return (1..12).map { HARFLER[r.nextInt(HARFLER.length)] }.joinToString("")
    }

    fun yaz(kod: String) = kod.chunked(4).joinToString("-")

    fun mesaj(ad: String, adres: String, kod: String) =
        "$ad, Şantiye Takip uygulamasına giriş davetin. Bu mesajın tamamını kopyalayıp uygulamanın ilk ekranına yapıştır.\n\n" +
            "$adres\nKod: ${yaz(kod)}\n\nKod 7 gün geçerli ve bir kez kullanılır."
}
