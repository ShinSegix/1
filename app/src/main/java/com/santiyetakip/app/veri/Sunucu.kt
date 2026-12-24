package com.santiyetakip.app.veri

import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Drive tarafının bilerek verdiği ret. Yeniden denemek sonucu değiştirmez (MESGUL ve SUNUCU dışında). */
class SunucuHatasi(val kod: String, mesaj: String) : Exception(mesaj) {
    val gecici get() = kod == "MESGUL" || kod == "SUNUCU"
}

/** Yönetici hesabındaki Apps Script web uygulamasıyla konuşur. */
class Sunucu(
    private val adres: String,
    private val izinliMi: (URL) -> Boolean = {
        it.protocol == "https" && (it.host == "script.google.com" || it.host.endsWith(".googleusercontent.com"))
    }
) {
    @Throws(IOException::class, SunucuHatasi::class)
    fun gonder(istek: JSONObject): JSONObject {
        val govde = istek.toString().toByteArray(Charsets.UTF_8)
        var url = URL(adres)
        if (!izinliMi(url)) throw IOException("Sunucu adresi geçersiz")
        var c = ac(url)
        c.requestMethod = "POST"
        c.doOutput = true
        c.setFixedLengthStreamingMode(govde.size)
        c.setRequestProperty("Content-Type", "text/plain;charset=utf-8")
        c.outputStream.use { it.write(govde) }

        // Google cevabı tek kullanımlık başka bir adresten verir; o adres GET ile okunur.
        var adim = 0
        while (c.responseCode in 301..308 && adim++ < 5) {
            val yer = c.getHeaderField("Location") ?: throw IOException("Yönlendirme adresi yok")
            c.disconnect()
            url = URL(url, yer)
            if (!izinliMi(url)) throw SunucuHatasi("ADRES", "Google giriş istedi. Dağıtımda erişim \"Herkes\" seçilmeli.")
            c = ac(url)
        }
        val kod = c.responseCode
        val metin = try {
            (if (kod in 200..299) c.inputStream else c.errorStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        } finally {
            c.disconnect()
        }
        if (kod !in 200..299) throw IOException("Sunucu $kod cevabı verdi")
        val cevap = try {
            JSONObject(metin)
        } catch (e: JSONException) {
            throw SunucuHatasi("ADRES", "Drive tarafı beklenen cevabı vermedi. Adresi ve erişimin \"Herkes\" olduğunu kontrol et.")
        }
        if (cevap.has("hata")) throw SunucuHatasi(cevap.getString("hata"), cevap.optString("mesaj"))
        return cevap
    }

    private fun ac(url: URL) = (url.openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = false
        connectTimeout = 20_000
        readTimeout = 90_000
        useCaches = false
    }
}
