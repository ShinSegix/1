import com.santiyetakip.app.veri.*
import kotlinx.coroutines.*
import java.io.File
import java.net.URL
import java.time.LocalDate
import com.santiyetakip.app.veri.Kurallar.Hucre

class BellekDepo : Depo {
    val n = HashMap<String, LinkedHashMap<String, String>>(); val k = ArrayList<Bekleyen>(); val e = ArrayList<BekleyenEk>(); val r = ArrayList<Ret>(); val a = HashMap<String, String>(); var s = 0L
    override fun nesneler(tablo: String) = n[tablo]?.values?.toList() ?: emptyList()
    override fun nesneYaz(tablo: String, nesneler: Map<String, String>) { n.getOrPut(tablo) { LinkedHashMap() }.putAll(nesneler) }
    override fun tabloSil(tablo: String) { n.remove(tablo) }
    override fun kuyruk() = k.toList()
    override fun kuyrugaEkle(veri: String): Long { k += Bekleyen(++s, veri); return s }
    override fun kuyruktanSil(no: Long) { k.removeIf { it.no == no } }
    override fun ekKuyrugu() = e.toList()
    override fun ekEkle(ek: BekleyenEk) { e += ek }
    override fun ekSil(id: String) { e.removeIf { it.id == id } }
    override fun retler() = r.toList()
    override fun retEkle(veri: String, mesaj: String) { r += Ret(++s, veri, mesaj) }
    override fun retSil(no: Long) { r.removeIf { it.no == no } }
    override fun ayar(ad: String) = a[ad]
    override fun ayarYaz(ad: String, deger: String?) { if (deger == null) a.remove(ad) else a[ad] = deger }
    override fun hepsiniSil() { n.clear(); k.clear(); e.clear(); r.clear(); a.clear() }
}
var sayac = 0
fun bak(ad: String, x: Boolean) { sayac++; if (!x) { println("HATA: $ad"); kotlin.system.exitProcess(1) } else println("tamam: $ad") }
const val ADRES = "http://localhost:8931/exec"

class Telefon(ad: String) {
    var cevrimici = true
    val m = Merkez(BellekDepo(), File("/tmp/tel_$ad").apply { deleteRecursively() }, { Sunucu(if (cevrimici) it else "http://localhost:1/exec") { true } })
    val d get() = m.durum.value
    suspend fun es() = m.esitle()
}

fun main(): Unit = runBlocking<Unit> {
    // Kurallar
    val s0 = Santiye("santiye-0001", "Bilkent", "Bilkent konut", "Şef", "2026-12-01",
        listOf(Blok("A", "A blok", Kurallar.katlar(0, false, 27, false)), Blok("B", "B blok", Kurallar.katlar(1, true, 5, true))), Kurallar.ORNEK_KALEMLER)
    bak("kat listesi", Kurallar.katlar(2, true, 2, true) == listOf("TEMEL", "B2", "B1", "Z", "N1", "N2"))
    bak("hücre sayısı", Kurallar.hucreler(s0).size == 27 * 5 + 7 * 5 + 3 + 1)
    val plan = Kurallar.planla(s0, emptyMap())
    fun h(b: String, k: String, l: String) = Hucre(s0.id, b, k, l)
    bak("plan: 1. kat kalıp 4 gün", plan[h("A", "N1", "kalip").id] == LocalDate.parse("2026-12-04"))
    bak("plan: 1. kat beton", plan[h("A", "N1", "beton").id] == LocalDate.parse("2026-12-07"))
    bak("plan: 27. kat beton", plan[h("A", "N27", "beton").id] == LocalDate.parse("2026-12-01").plusDays(27 * 7 - 1L))
    val elle = Kurallar.planla(s0, mapOf(h("A", "N1", "beton").id to Is(h("A", "N1", "beton").id, plan = "2027-01-01")))
    bak("elle plan sonrakini kaydırır", elle[h("A", "N2", "kalip").id] == LocalDate.parse("2027-01-05"))
    val bg = LocalDate.parse("2026-12-24")
    bak("renk: geciken", Kurallar.renk(s0, emptyMap(), plan, h("A", "N1", "kalip"), bg) == Kurallar.Renk.GECIKTI)
    bak("renk: kilitli", Kurallar.renk(s0, emptyMap(), plan, h("A", "N3", "duvar"), bg) == Kurallar.Renk.KILITLI)
    bak("temelde duvar yok, zemin kalıbı temele bağlı değil bodruma bağlı", Kurallar.onculler(s0, h("B", "Z", "kalip")) == listOf(h("B", "B1", "beton")))
    bak("döngü", Kurallar.donguVar(listOf(Kalem("a", "a", once = listOf("b")), Kalem("b", "b", once = listOf("a")))) && !Kurallar.donguVar(s0.kalemler))
    // Davet
    val mesaj = Davet.mesaj("Ali", "https://script.google.com/macros/s/AKfy-cbX_1/exec", "ABCDEFGH2345")
    bak("davet okunur", Davet.adres(mesaj) == "https://script.google.com/macros/s/AKfy-cbX_1/exec" && Davet.kod(mesaj) == "ABCDEFGH2345")
    bak("yönetici davetini elle yazma", Davet.kod("https://script.google.com/macros/s/AKfy-cbX_1ABCDEFGHJKL/exec ABCDEFGH2345") == "ABCDEFGH2345" && Davet.adres("https://kotu.com/macros/s/x/exec") == null)

    // İki telefon, gerçek HTTP
    val y = Telefon("yonetici"); val sef = Telefon("sef"); val patron = Telefon("patron")
    bak("yanlış kod", y.m.giris(ADRES, "YANLISKOD123", "t")!!.contains("Kod yanlış"))
    bak("yönetici girişi", y.m.giris(ADRES, URL("http://localhost:8931/kod").readText(), "t") == null && y.d.ben?.rol == Rol.YONETICI)
    val s = s0.copy(baslangic = y.d.bugun.minusDays(10).toString())
    y.m.santiyeKaydet(s); y.es()
    val c1 = Davet.yeniKod(); val c2 = Davet.yeniKod()
    y.m.kisiKaydet(Kisi("kisi-sef-01", "Saha şefi", Rol.KULLANICI, listOf("demir", "duvar")), c1); y.m.kisiKaydet(Kisi("kisi-pat-01", "Patron", Rol.GOZLEMCI), c2); y.es()
    bak("kişiler", y.d.kisiler.size == 3 && y.d.bekleyen == 0)
    bak("şef ve patron girişi", sef.m.giris(ADRES, c1, "t") == null && patron.m.giris(ADRES, c2, "t") == null && sef.d.santiye?.ad == "Bilkent" && sef.d.kisiler.isEmpty())
    val bugun = y.d.bugun.toString()
    fun hid(b: String, k: String, l: String) = Hucre(s.id, b, k, l).id

    // İnternetsiz kayıt
    sef.cevrimici = false
    val ek = Ek(sef.m.yeniKimlik(), "image/jpeg"); val bayt = ByteArray(50_000) { (it * 7).toByte() }; sef.m.ekDosyasi(ek).writeBytes(bayt)
    sef.m.kayitKaydet(Kayit("kayit-000001", s.id, bugun, "MALZEME", "C35 beton", "48,5", "m³", "Hazır beton", listOf(ek)), listOf(ek))
    sef.m.isKaydet(Is(hid("A", "N1", "demir"), BITTI, bugun, bugun), emptyList())   // kalıp bitmedi: reddedilecek
    bak("internetsiz: kayıt telefonda görünür ve bekler", !sef.es() && sef.d.kayitlar.size == 1 && sef.d.bekleyen == 3 && sef.d.baglantiHatasi != null)
    y.es(); bak("diğer telefonda henüz yok", y.d.kayitlar.isEmpty())
    sef.cevrimici = true
    bak("internet gelince gider", sef.es() && sef.d.bekleyen == 0 && sef.d.kayitlar[0].girenAd == "Saha şefi" && sef.d.kayitlar[0].saat > 0)
    bak("sırası gelmeyen iş geri döner ve söylenir", sef.d.isler[hid("A", "N1", "demir")] == null && sef.d.retler.single().let { it.mesaj == "Önce A blok 1. kat kalıp bitmeli" && it.ozet(sef.d) == "A blok 1. kat demir" })
    y.es(); patron.es()
    bak("patronda ve yöneticide görünür", y.d.kayitlar.size == 1 && patron.d.kayitlar[0].metin == "C35 beton")
    bak("fotoğraf Drive üzerinden iner", patron.m.ekGetir(ek)!!.readBytes().contentEquals(bayt))
    // İş sırası iki telefon arasında
    y.m.isKaydet(Is(hid("A", "N1", "kalip"), BITTI, bugun, bugun), emptyList()); y.es(); sef.es()
    sef.m.isKaydet(Is(hid("A", "N1", "demir"), BITTI, bugun, bugun), emptyList()); sef.es(); patron.es()
    bak("sırası gelince işaretlenir", patron.d.isler[hid("A", "N1", "demir")]?.durum == BITTI)
    patron.m.isKaydet(Is(hid("A", "N1", "beton"), BITTI, bugun, bugun), emptyList()); patron.es()
    bak("patron değiştiremez", patron.d.retler.last().mesaj.contains("Gözlemci") && patron.d.isler[hid("A", "N1", "beton")] == null)
    // Düzeltme ve silme
    y.m.kayitKaydet(y.d.kayitlar[0].copy(miktar = "50"), emptyList()); y.es(); sef.es()
    bak("yönetici düzeltmesi imzalı", sef.d.kayitlar[0].let { it.miktar == "50" && it.duzeltenAd == "Yönetici" && imza(it).contains("düzelten Yönetici") })
    sef.m.kayitKaydet(Kayit("kayit-000002", s.id, y.d.bugun.minusDays(9).toString(), "IS", "eski"), emptyList()); sef.es()
    bak("eski gün kilitli", sef.d.retler.last().mesaj.contains("kilitli") && sef.d.kayitlar.size == 1)
    y.m.gunAc(s.id, y.d.bugun.minusDays(9).toString()); y.es(); sef.es()
    sef.m.kayitKaydet(Kayit("kayit-000003", s.id, y.d.bugun.minusDays(9).toString(), "IS", "eski"), emptyList()); sef.es()
    bak("yönetici açınca girilir", sef.d.kayitlar.size == 2)
    // Rapor
    listOf(Triple("PERSONEL", "Kalıp ekibi", "12"), Triple("PERSONEL", "Demirci", "8"), Triple("HAVA", "Güneşli", "5")).forEachIndexed { n, (t, a, q) ->
        y.m.kayitKaydet(Kayit("kayit-10000$n", s.id, bugun, t, a, q, Tur.bul(t).birim), emptyList()) }
    y.es()
    val r = Raporlar.gunluk(y.d.santiye!!, y.d.kayitlar, y.d.isler, y.d.bugun, y.d.bugun)
    bak("rapor içeriği", r.hava == "Güneşli, 5 °C" && r.ekler.size == 1 && r.bolumler.map { it.baslik } == listOf("Bugün biten işler", "Gelen malzeme ve irsaliyeler", "Şantiye personeli ve alt yükleniciler") && r.bolumler[2].satirlar.last() == "Toplam: 20 kişi" && r.bolumler[1].satirlar[0] == "C35 beton, 50 m³, Hazır beton")
    println(r.bolumler); println(r.ilerleme)
    // Kişiyi çıkarma
    y.m.kisiKaydet(y.d.kisiler.first { it.id == "kisi-sef-01" }.copy(aktif = false)); y.es(); sef.es()
    bak("çıkarılan kişinin oturumu kapanır", sef.d.ben == null && sef.d.baglantiHatasi!!.contains("Oturum"))
    // Yanlış dağıtım
    bak("HTML dönen adres anlaşılır hata verir", y.m.giris("http://localhost:8931/giris-sayfasi", "X", "t")!!.contains("Herkes"))
    println("$sayac denetim geçti"); kotlin.system.exitProcess(0)
}
