/**
 * Şantiye Takip - Drive tarafı (Google Apps Script)
 *
 * Bu kod senin Google hesabında, senin Drive'ında çalışır. Telefonlar tabloya ve
 * klasöre doğrudan erişmez; her istek buradan geçer. Rol, kısım, 3 gün kuralı ve
 * iş sırası burada denetlenir.
 *
 * Kurulum: önce "kur" işlevini bir kez çalıştır, sonra Web uygulaması olarak dağıt.
 */

var TABLOLAR = {
  kisiler: ['id', 'surum', 'veri', 'ad', 'rol'],
  oturumlar: ['id', 'surum', 'veri'],
  santiyeler: ['id', 'surum', 'veri', 'ad'],
  isler: ['id', 'surum', 'veri', 'durum', 'basla', 'bitir', 'yapan'],
  kayitlar: ['id', 'surum', 'veri', 'gun', 'tur', 'metin', 'miktar', 'birim', 'firma', 'giren'],
  ekler: ['id', 'surum', 'veri']
};
var DUZELTME_GUNU = 3;      // bugün ve önceki 3 gün açık
var KOD_GECERLILIK_GUNU = 7;
var SAAT_DILIMI = 'Europe/Istanbul';
var EN_BUYUK_EK = 12 * 1024 * 1024;
var EK_TURLERI = { 'image/jpeg': 'jpg', 'image/png': 'png', 'application/pdf': 'pdf' };
var KAYIT_TURLERI = ['IS', 'MALZEME', 'PERSONEL', 'MAKINE', 'NAKLIYE', 'GIDEN', 'YEMEK', 'HAVA', 'UYGUNSUZ', 'ISTEK'];

/* ---------- Kurulum: elle çalıştırılan işlevler ---------- */

/** Tabloyu ve fotoğraf klasörünü oluşturur, yönetici kodunu yazar. Tekrar çalıştırmak zarar vermez. */
function kur() {
  var ozellik = PropertiesService.getScriptProperties();
  if (!ozellik.getProperty('TABLO')) {
    var klasor = DriveApp.createFolder('Şantiye Takip Verileri');
    var tablo = SpreadsheetApp.create('Şantiye Takip Veritabanı');
    DriveApp.getFileById(tablo.getId()).moveTo(klasor);
    var fotolar = klasor.createFolder('Fotoğraflar ve irsaliyeler');
    Object.keys(TABLOLAR).forEach(function (ad) {
      var s = tablo.insertSheet(ad);
      s.getRange(1, 1, s.getMaxRows(), TABLOLAR[ad].length).setNumberFormat('@');
      s.getRange(1, 1, 1, TABLOLAR[ad].length).setValues([TABLOLAR[ad]]);
      s.setFrozenRows(1);
    });
    var ilk = tablo.getSheets()[0];
    if (!TABLOLAR[ilk.getName()]) tablo.deleteSheet(ilk);
    ozellik.setProperty('TABLO', tablo.getId());
    ozellik.setProperty('FOTO_KLASORU', fotolar.getId());
    ozellik.setProperty('SURUM', '0');
  }
  yoneticiKodu();
}

/** Yönetici için yeni giriş kodu üretir. Telefonunu değiştirirsen bunu çalıştır. */
function yoneticiKodu() {
  var kod = kilitle(function () {
    var d = depoAc();
    var y = null;
    d.hepsi('kisiler').forEach(function (k) { if (k.rol === 'YONETICI' && k.aktif && !y) y = k; });
    if (!y) {
      y = { id: Utilities.getUuid(), ad: 'Yönetici', rol: 'YONETICI', kalemler: [], bloklar: [], aktif: true };
    }
    var yeniKod = kodUret();
    y.kodOzeti = ozet(yeniKod);
    y.kodSonu = Date.now() + KOD_GECERLILIK_GUNU * 86400000;
    d.yaz('kisiler', y);
    d.kaydet();
    return yeniKod;
  });
  Logger.log('YÖNETİCİ KODU: ' + kod + '  (7 gün geçerli, bir kez kullanılır)');
  return kod;
}

/* ---------- Web uygulaması ---------- */

function doGet() {
  return ContentService.createTextOutput('Şantiye Takip sunucusu çalışıyor. Bu adresi uygulamaya gir.');
}

function doPost(e) {
  var cevap;
  try {
    var istek = JSON.parse(e.postData.contents);
    cevap = istegiIsle(istek);
  } catch (err) {
    cevap = err && err.kural ? { hata: err.kod, mesaj: err.message }
                             : { hata: 'SUNUCU', mesaj: 'Drive tarafında hata: ' + (err && err.message) };
  }
  return ContentService.createTextOutput(JSON.stringify(cevap)).setMimeType(ContentService.MimeType.JSON);
}

function istegiIsle(istek) {
  switch (istek.islem) {
    case 'giris': return kilitle(function () { return giris(istek); });
    case 'esitle': return esitle(istek);
    case 'ekYukle': return ekYukle(istek);
    case 'ekAl': return ekAl(istek);
    default: throw kural('ISTEK', 'Bilinmeyen istek');
  }
}

/* ---------- Giriş ---------- */

function giris(istek) {
  var d = depoAc();
  var aranan = ozet(String(istek.kod || '').toUpperCase().replace(/[^A-Z0-9]/g, ''));
  var kisi = null;
  d.hepsi('kisiler').forEach(function (k) {
    if (k.aktif && k.kodOzeti && k.kodOzeti === aranan && k.kodSonu > Date.now()) kisi = k;
  });
  if (!kisi) {
    Utilities.sleep(1500);
    throw kural('KOD', 'Kod yanlış ya da süresi dolmuş. Yöneticiden yeni kod iste.');
  }
  var anahtar = Utilities.getUuid() + Utilities.getUuid();
  delete kisi.kodOzeti;
  delete kisi.kodSonu;
  d.yaz('kisiler', kisi);
  d.yaz('oturumlar', { id: ozet(anahtar), kisi: kisi.id, cihaz: metin(istek.cihaz, 80), acilis: Date.now() });
  d.kaydet();
  return { anahtar: anahtar, ben: acikKisi(kisi) };
}

function oturumKisisi(d, anahtar) {
  var o = anahtar ? d.bul('oturumlar', ozet(String(anahtar))) : null;
  var k = o && !o.kapali ? d.bul('kisiler', o.kisi) : null;
  if (!k || !k.aktif) throw kural('OTURUM', 'Oturum kapandı. Yöneticiden yeni kod iste.');
  return k;
}

/* ---------- Eşitleme ---------- */

/**
 * Telefon bekleyen değişikliklerini gönderir, kendinde olmayan her şeyi alır.
 * Her işlem ayrı değerlendirilir: reddedilen işlem diğerlerini durdurmaz.
 */
function esitle(istek) {
  var islemler = istek.gonder || [];
  // Değişiklik yoksa kilide girmeden hızlı cevap.
  if (!islemler.length) {
    var onbellek = CacheService.getScriptCache();
    var guncel = onbellek.get('surum');
    if (guncel && guncel === String(istek.surum) && onbellek.get('o:' + ozet(String(istek.anahtar || '')))) {
      return { surum: Number(guncel), ayni: true, bugun: bugun() };
    }
  }
  return kilitle(function () {
    var d = depoAc();
    var ben = oturumKisisi(d, istek.anahtar);
    var sonuclar = islemler.map(function (i) {
      try {
        islemUygula(d, ben, i);
        return { no: i.no, tamam: true };
      } catch (err) {
        if (err && err.kural) return { no: i.no, tamam: false, mesaj: err.message };
        throw err;
      }
    });
    d.kaydet();
    ben = d.bul('kisiler', ben.id);
    if (!ben || !ben.aktif) throw kural('OTURUM', 'Oturum kapandı.');
    var once = Number(istek.surum || 0);
    var cevap = {
      surum: d.surum,
      bugun: bugun(),
      sonuclar: sonuclar,
      ben: acikKisi(ben),
      santiyeler: d.sonra('santiyeler', once),
      isler: d.sonra('isler', once),
      kayitlar: d.sonra('kayitlar', once)
    };
    if (ben.rol === 'YONETICI') cevap.kisiler = d.hepsi('kisiler').map(acikKisi);
    var bellek = CacheService.getScriptCache();
    bellek.put('o:' + ozet(String(istek.anahtar)), '1', 600);
    bellek.put('surum', String(d.surum), 600);
    return cevap;
  });
}

function islemUygula(d, ben, i) {
  switch (i.tur) {
    case 'kayit': return kayitYaz(d, ben, i.veri);
    case 'kayitSil': return kayitSil(d, ben, i.id);
    case 'is': return isYaz(d, ben, i.veri);
    case 'santiye': yoneticiOlmali(ben); return santiyeYaz(d, i.veri);
    case 'gunAc': yoneticiOlmali(ben); return gunAc(d, i);
    case 'kisi': yoneticiOlmali(ben); return kisiYaz(d, ben, i.veri);
    case 'cihazCikar': yoneticiOlmali(ben); return cihazCikar(d, i.id);
    default: throw kural('ISTEK', 'Bilinmeyen işlem');
  }
}

/* ---------- Günlük kayıtları ---------- */

function kayitYaz(d, ben, v) {
  girebilmeli(ben);
  idKontrol(v.id);
  var s = d.bul('santiyeler', v.santiye);
  if (!s) throw kural('VERI', 'Şantiye bulunamadı');
  gunKontrol(v.gun);
  if (KAYIT_TURLERI.indexOf(v.tur) < 0) throw kural('VERI', 'Kayıt türü geçersiz');
  var eski = d.bul('kayitlar', v.id);
  if (eski) {
    if (eski.silindi) throw kural('SILINMIS', 'Bu kayıt silinmiş');
    if (ben.rol !== 'YONETICI' && eski.giren !== ben.id) throw kural('YETKI', 'Bu kaydı ' + eski.girenAd + ' girdi, yalnız o ya da yönetici düzeltebilir');
    gunAcikOlmali(s, ben, eski.gun);
  }
  gunAcikOlmali(s, ben, v.gun);
  var k = {
    id: v.id, santiye: v.santiye, gun: v.gun, tur: v.tur,
    metin: metin(v.metin, 2000), miktar: metin(v.miktar, 40), birim: metin(v.birim, 20),
    firma: metin(v.firma, 200), ekler: eklerKontrol(v.ekler),
    giren: eski ? eski.giren : ben.id,
    girenAd: eski ? eski.girenAd : ben.ad,
    saat: eski ? eski.saat : Date.now()
  };
  if (!k.metin && !k.miktar && !k.ekler.length) throw kural('VERI', 'Boş kayıt');
  if (eski) {
    if (ayniIcerik(eski, k)) return;
    k.duzeltenAd = ben.ad;
    k.duzeltme = Date.now();
  }
  d.yaz('kayitlar', k);
}

function kayitSil(d, ben, id) {
  girebilmeli(ben);
  var eski = d.bul('kayitlar', id);
  if (!eski || eski.silindi) return;
  if (ben.rol !== 'YONETICI' && eski.giren !== ben.id) throw kural('YETKI', 'Bu kaydı yalnız giren kişi ya da yönetici silebilir');
  gunAcikOlmali(d.bul('santiyeler', eski.santiye), ben, eski.gun);
  eski.silindi = true;
  eski.duzeltenAd = ben.ad;
  eski.duzeltme = Date.now();
  d.yaz('kayitlar', eski);
}

function ayniIcerik(a, b) {
  return ['gun', 'tur', 'metin', 'miktar', 'birim', 'firma'].every(function (x) { return (a[x] || '') === (b[x] || ''); }) &&
    JSON.stringify(a.ekler || []) === JSON.stringify(b.ekler || []);
}

/** Kullanıcı için: bugün ve önceki DUZELTME_GUNU gün açıktır. */
function gunAcikOlmali(s, ben, gun) {
  if (gun > bugun()) throw kural('GUN', 'İleri tarihe kayıt girilemez');
  if (ben.rol === 'YONETICI') return;
  if (gun >= gunEkle(bugun(), -DUZELTME_GUNU)) return;
  if (s && s.acikGunler && s.acikGunler[gun] > Date.now()) return;
  throw kural('GUN', gunYaz(gun) + ' günü kilitli. Yönetici açabilir.');
}

function gunAc(d, i) {
  var s = d.bul('santiyeler', i.santiye);
  if (!s) throw kural('VERI', 'Şantiye bulunamadı');
  gunKontrol(i.gun);
  s.acikGunler = s.acikGunler || {};
  Object.keys(s.acikGunler).forEach(function (g) { if (s.acikGunler[g] < Date.now()) delete s.acikGunler[g]; });
  s.acikGunler[i.gun] = Date.now() + 86400000;
  d.yaz('santiyeler', s);
}

/* ---------- İş takibi ---------- */

/** Hücre kimliği: santiye|blok|kat|kalem */
function hucreId(santiye, blok, kat, kalem) { return [santiye, blok, kat, kalem].join('|'); }

function kalemBul(s, id) {
  for (var i = 0; i < s.kalemler.length; i++) if (s.kalemler[i].id === id) return s.kalemler[i];
  return null;
}

function hucreVar(kalem, kat) {
  if (kalem.genel) return kat === 'GENEL';
  if (kat === 'GENEL') return false;
  return kat !== 'TEMEL' || !!kalem.temel;
}

/** Bir hücreden önce bitmesi gereken hücreler. */
function onculler(s, blokId, kat, kalem) {
  if (kalem.genel) return [];
  var blok = s.bloklar.filter(function (b) { return b.id === blokId; })[0];
  if (!blok) return [];
  var liste = [];
  (kalem.once || []).forEach(function (o) {
    var k = kalemBul(s, o);
    if (k && hucreVar(k, kat)) liste.push(hucreId(s.id, blokId, kat, o));
  });
  var sira = blok.katlar.indexOf(kat);
  if (sira > 0) (kalem.altKat || []).forEach(function (o) {
    var k = kalemBul(s, o);
    if (k && hucreVar(k, blok.katlar[sira - 1])) liste.push(hucreId(s.id, blokId, blok.katlar[sira - 1], o));
  });
  return liste;
}

/** Bu hücreyi bekleyen hücreler. */
function ardillar(s, blokId, kat, kalemId) {
  var blok = s.bloklar.filter(function (b) { return b.id === blokId; })[0];
  if (!blok) return [];
  var sira = blok.katlar.indexOf(kat), liste = [];
  s.kalemler.forEach(function (k) {
    if (k.genel) return;
    if ((k.once || []).indexOf(kalemId) >= 0 && hucreVar(k, kat)) liste.push(hucreId(s.id, blokId, kat, k.id));
    if (sira >= 0 && sira < blok.katlar.length - 1 && (k.altKat || []).indexOf(kalemId) >= 0 && hucreVar(k, blok.katlar[sira + 1]))
      liste.push(hucreId(s.id, blokId, blok.katlar[sira + 1], k.id));
  });
  return liste;
}

function hucreAdi(s, id) {
  var p = id.split('|'), k = kalemBul(s, p[3]);
  var blok = s.bloklar.filter(function (b) { return b.id === p[1]; })[0];
  if (p[2] === 'GENEL') return k ? k.ad : p[3];
  return (s.bloklar.length > 1 && blok ? blok.ad + ' ' : '') + katAdi(p[2]) + ' ' + (k ? k.ad.toLocaleLowerCase('tr') : p[3]);
}

function katAdi(kat) {
  if (kat === 'TEMEL') return 'Temel';
  if (kat === 'Z') return 'Zemin kat';
  if (kat === 'GENEL') return 'Genel';
  return kat.charAt(0) === 'B' ? kat.substring(1) + '. bodrum' : kat.substring(1) + '. kat';
}

function isYaz(d, ben, v) {
  girebilmeli(ben);
  var p = String(v.id || '').split('|');
  var s = d.bul('santiyeler', p[0]);
  if (p.length !== 4 || !s) throw kural('VERI', 'İş bulunamadı');
  var kalem = kalemBul(s, p[3]);
  var blok = s.bloklar.filter(function (b) { return b.id === p[1]; })[0];
  if (!kalem || !hucreVar(kalem, p[2])) throw kural('VERI', 'İş bulunamadı');
  if (!kalem.genel && (!blok || blok.katlar.indexOf(p[2]) < 0)) throw kural('VERI', 'İş bulunamadı');
  if (ben.rol !== 'YONETICI') {
    if ((ben.kalemler || []).indexOf(p[3]) < 0) throw kural('YETKI', kalem.ad + ' senin kısmında değil');
    if (!kalem.genel && (ben.bloklar || []).length && ben.bloklar.indexOf(p[1]) < 0) throw kural('YETKI', blok.ad + ' senin kısmında değil');
  }
  if (['BOS', 'DEVAM', 'BITTI'].indexOf(v.durum) < 0) throw kural('VERI', 'Durum geçersiz');
  var eski = d.bul('isler', v.id) || { id: v.id, durum: 'BOS', basla: '', bitir: '', not: '', ekler: [], plan: '' };
  var bitti = function (id) { var x = d.bul('isler', id); return !!x && x.durum === 'BITTI'; };

  if (v.durum !== 'BOS' && v.durum !== eski.durum) {
    onculler(s, p[1], p[2], kalem).forEach(function (o) {
      if (!bitti(o)) throw kural('SIRA', 'Önce ' + hucreAdi(s, o) + ' bitmeli');
    });
  }
  if (eski.durum === 'BITTI' && v.durum !== 'BITTI') {
    ardillar(s, p[1], p[2], p[3]).forEach(function (a) {
      var x = d.bul('isler', a);
      if (x && x.durum !== 'BOS') throw kural('SIRA', 'Önce ' + hucreAdi(s, a) + ' işini geri al');
    });
  }
  var geriAliniyor = (eski.durum === 'BITTI' && v.durum !== 'BITTI') || (eski.durum === 'DEVAM' && v.durum === 'BOS');
  if (geriAliniyor) gunAcikOlmali(s, ben, eski.bitir || eski.basla);
  var yeni = {
    id: v.id, durum: v.durum,
    basla: v.durum === 'BOS' ? '' : (v.basla || v.bitir || bugun()),
    bitir: v.durum === 'BITTI' ? (v.bitir || bugun()) : '',
    not: metin(v.not, 1000), ekler: eklerKontrol(v.ekler),
    plan: ben.rol === 'YONETICI' ? (v.plan || '') : (eski.plan || ''),
    yapan: ben.id, yapanAd: ben.ad, saat: Date.now()
  };
  if (yeni.plan) gunKontrol(yeni.plan);
  ['basla', 'bitir'].forEach(function (x) {
    if (!yeni[x]) return;
    gunKontrol(yeni[x]);
    if (yeni[x] !== eski[x]) gunAcikOlmali(s, ben, yeni[x]);
  });
  if (yeni.basla && yeni.bitir && yeni.bitir < yeni.basla) throw kural('VERI', 'Bitiş, başlangıçtan önce olamaz');
  d.yaz('isler', yeni);
}

/* ---------- Şantiye ve kişiler (yönetici) ---------- */

function santiyeYaz(d, v) {
  idKontrol(v.id);
  var ad = metin(v.ad, 100);
  if (!ad) throw kural('VERI', 'Şantiye adı boş');
  if (!v.bloklar || !v.bloklar.length || !v.kalemler || !v.kalemler.length) throw kural('VERI', 'En az bir blok ve bir kalem gerekli');
  if (v.baslangic) gunKontrol(v.baslangic);
  var kimlik = /^[A-Za-z0-9_-]{1,40}$/;
  var s = {
    id: v.id, ad: ad, isAdi: metin(v.isAdi, 200), sef: metin(v.sef, 100), baslangic: v.baslangic || '',
    bloklar: v.bloklar.map(function (b) {
      if (!kimlik.test(b.id)) throw kural('VERI', 'Blok geçersiz');
      if (!b.katlar.every(function (k) { return /^(TEMEL|Z|B\d{1,2}|N\d{1,3})$/.test(k); })) throw kural('VERI', 'Kat geçersiz');
      return { id: b.id, ad: metin(b.ad, 40), katlar: b.katlar };
    }),
    kalemler: v.kalemler.map(function (k) {
      if (!kimlik.test(k.id)) throw kural('VERI', 'Kalem geçersiz');
      return {
        id: k.id, ad: metin(k.ad, 40), sure: Math.max(1, Math.min(999, Number(k.sure) || 1)),
        once: k.genel ? [] : (k.once || []), altKat: k.genel ? [] : (k.altKat || []), temel: !!k.temel, genel: !!k.genel
      };
    })
  };
  if (donguVar(s.kalemler)) throw kural('VERI', 'Kalem sırası kendi kendine dönüyor. "Önce bitecek" seçimlerini düzelt.');
  var eski = d.bul('santiyeler', v.id);
  s.acikGunler = eski && eski.acikGunler ? eski.acikGunler : {};
  d.yaz('santiyeler', s);
}

function donguVar(kalemler) {
  var durum = {}, harita = {};
  kalemler.forEach(function (k) { harita[k.id] = k; });
  function gez(id) {
    if (!harita[id] || durum[id] === 2) return false;
    if (durum[id] === 1) return true;
    durum[id] = 1;
    var dongu = (harita[id].once || []).some(gez);
    durum[id] = 2;
    return dongu;
  }
  return kalemler.some(function (k) { return gez(k.id); });
}

function kisiYaz(d, ben, v) {
  idKontrol(v.id);
  if (['YONETICI', 'KULLANICI', 'GOZLEMCI'].indexOf(v.rol) < 0) throw kural('VERI', 'Rol geçersiz');
  var ad = metin(v.ad, 80);
  if (!ad) throw kural('VERI', 'Ad boş');
  var k = d.bul('kisiler', v.id) || { id: v.id, aktif: true };
  if (v.id === ben.id && (v.rol !== 'YONETICI' || v.aktif === false)) throw kural('YETKI', 'Kendi yöneticiliğini kaldıramazsın');
  k.ad = ad;
  k.rol = v.rol;
  k.kalemler = (v.kalemler || []).map(String);
  k.bloklar = (v.bloklar || []).map(String);
  k.aktif = v.aktif !== false;
  if (v.yeniKod) {   // kodu telefon üretir, sunucuya yalnız kaydı gelir
    var temiz = String(v.yeniKod).toUpperCase().replace(/[^A-Z0-9]/g, '');
    if (temiz.length < 10) throw kural('VERI', 'Kod kısa');
    k.kodOzeti = ozet(temiz);
    k.kodSonu = Date.now() + KOD_GECERLILIK_GUNU * 86400000;
  }
  d.yaz('kisiler', k);
  if (!k.aktif) cihazCikar(d, k.id);
}

function cihazCikar(d, kisiId) {
  d.hepsi('oturumlar').forEach(function (o) {
    if (o.kisi === kisiId && !o.kapali) {
      o.kapali = true;
      d.yaz('oturumlar', o);
      CacheService.getScriptCache().remove('o:' + o.id);
    }
  });
}

function acikKisi(k) {
  return { id: k.id, ad: k.ad, rol: k.rol, kalemler: k.kalemler || [], bloklar: k.bloklar || [], aktif: !!k.aktif, kodSonu: k.kodSonu || 0 };
}

/* ---------- Fotoğraf ve PDF ---------- */

function ekYukle(istek) {
  var tur = EK_TURLERI[istek.mime];
  if (!tur) throw kural('VERI', 'Yalnız fotoğraf ve PDF yüklenebilir');
  idKontrol(istek.id);
  var d = depoAc();
  var ben = oturumKisisi(d, istek.anahtar);
  girebilmeli(ben);
  if (d.bul('ekler', istek.id)) return { tamam: true };
  var sahip = d.bul(istek.tablo === 'isler' ? 'isler' : 'kayitlar', istek.sahip);
  var izinli = sahip && (sahip.ekler || []).some(function (x) { return x.id === istek.id; }) &&
    (ben.rol === 'YONETICI' || istek.tablo === 'isler' || sahip.giren === ben.id);
  if (!izinli) throw kural('YETKI', 'Fotoğrafın kaydı bulunamadı');
  if (String(istek.veri || '').length > EN_BUYUK_EK * 1.4) throw kural('VERI', 'Dosya çok büyük');
  var baytlar = Utilities.base64Decode(istek.veri);
  var gun = sahip.gun || sahip.bitir || sahip.basla || bugun();
  var ad = gun + ' ' + (istek.mime === 'application/pdf' ? 'irsaliye' : 'fotoğraf') + ' ' + String(istek.id).substring(0, 8) + '.' + tur;
  var dosya = ayKlasoru(gun.substring(0, 7)).createFile(Utilities.newBlob(baytlar, istek.mime, ad));
  return kilitle(function () {
    var d2 = depoAc();
    if (d2.bul('ekler', istek.id)) dosya.setTrashed(true);   // aynı fotoğraf iki kez gelmiş
    else {
      d2.yaz('ekler', { id: istek.id, dosya: dosya.getId(), mime: istek.mime });
      d2.kaydet();
    }
    return { tamam: true };
  });
}

function ekAl(istek) {
  var d = depoAc();
  oturumKisisi(d, istek.anahtar);
  var ek = d.bul('ekler', istek.id);
  if (!ek) throw kural('YOK', 'Fotoğraf henüz yüklenmemiş');
  return { mime: ek.mime, veri: Utilities.base64Encode(DriveApp.getFileById(ek.dosya).getBlob().getBytes()) };
}

function ayKlasoru(ay) {
  var ana = DriveApp.getFolderById(PropertiesService.getScriptProperties().getProperty('FOTO_KLASORU'));
  var var_ = ana.getFoldersByName(ay);
  return var_.hasNext() ? var_.next() : ana.createFolder(ay);
}

function eklerKontrol(ekler) {
  return (ekler || []).slice(0, 30).map(function (x) {
    idKontrol(x.id);
    if (!EK_TURLERI[x.mime]) throw kural('VERI', 'Ek türü geçersiz');
    return { id: x.id, mime: x.mime };
  });
}

/* ---------- Depo: tabloyu okuyup yazar ---------- */

function depoAc() {
  var ozellik = PropertiesService.getScriptProperties();
  var kimlik = ozellik.getProperty('TABLO');
  if (!kimlik) throw kural('KURULUM', 'Önce "kur" işlevini çalıştır');
  var kitap = SpreadsheetApp.openById(kimlik);
  var bellek = {}, kirli = false;
  var d = { surum: Number(ozellik.getProperty('SURUM') || 0) };

  function yukle(tablo) {
    if (bellek[tablo]) return bellek[tablo];
    var sayfa = kitap.getSheetByName(tablo), son = sayfa.getLastRow();
    var satirlar = son > 1 ? sayfa.getRange(2, 1, son - 1, 3).getValues() : [];
    var t = { sayfa: sayfa, harita: {}, sira: [], degisen: {}, son: Math.max(son, 1) };
    satirlar.forEach(function (r, i) {
      if (!r[0]) return;
      t.harita[r[0]] = { surum: Number(r[1]), veri: String(r[2]), satir: i + 2 };
      t.sira.push(r[0]);
    });
    return (bellek[tablo] = t);
  }
  d.bul = function (tablo, id) {
    var x = yukle(tablo).harita[id];
    return x ? JSON.parse(x.veri) : null;
  };
  d.hepsi = function (tablo) {
    var t = yukle(tablo);
    return t.sira.map(function (id) { return JSON.parse(t.harita[id].veri); });
  };
  d.sonra = function (tablo, surum) {
    var t = yukle(tablo);
    return t.sira.filter(function (id) { return t.harita[id].surum > surum; })
      .map(function (id) { return JSON.parse(t.harita[id].veri); });
  };
  d.yaz = function (tablo, nesne) {
    var t = yukle(tablo);
    if (!kirli) { d.surum++; kirli = true; }
    var x = t.harita[nesne.id];
    if (!x) {
      x = t.harita[nesne.id] = { satir: ++t.son };
      t.sira.push(nesne.id);
    }
    x.surum = d.surum;
    x.veri = JSON.stringify(nesne);
    t.degisen[nesne.id] = nesne;
  };
  d.kaydet = function () {
    if (!kirli) return;
    Object.keys(bellek).forEach(function (tablo) {
      var t = bellek[tablo], sutun = TABLOLAR[tablo];
      Object.keys(t.degisen).forEach(function (id) {
        var n = t.degisen[id], x = t.harita[id];
        var satir = sutun.map(function (s, i) {
          return i === 0 ? id : i === 1 ? String(x.surum) : i === 2 ? x.veri : guvenliHucre(okunur(n, s));
        });
        if (x.satir > t.sayfa.getMaxRows()) t.sayfa.insertRowsAfter(t.sayfa.getMaxRows(), 200);
        t.sayfa.getRange(x.satir, 1, 1, sutun.length).setNumberFormat('@').setValues([satir]);
      });
      t.degisen = {};
    });
    ozellik.setProperty('SURUM', String(d.surum));
    CacheService.getScriptCache().put('surum', String(d.surum), 600);
    SpreadsheetApp.flush();
    kirli = false;
  };
  return d;
}

function okunur(n, sutun) {
  if (sutun === 'giren') return n.girenAd;
  if (sutun === 'yapan') return n.yapanAd;
  return n[sutun];
}

/** Metin formül olarak çalışmasın. */
function guvenliHucre(x) {
  var m = x === undefined || x === null ? '' : String(x);
  return /^[=+\-@]/.test(m) ? "'" + m : m;
}

/* ---------- Yardımcılar ---------- */

function kilitle(is) {
  var kilit = LockService.getScriptLock();
  if (!kilit.tryLock(25000)) throw kural('MESGUL', 'Sunucu meşgul, birazdan yeniden denenecek');
  try { return is(); } finally { kilit.releaseLock(); }
}

function kural(kod, mesaj) {
  var e = new Error(mesaj);
  e.kural = true;
  e.kod = kod;
  return e;
}

function yoneticiOlmali(ben) { if (ben.rol !== 'YONETICI') throw kural('YETKI', 'Bunu yalnız yönetici yapabilir'); }
function girebilmeli(ben) { if (ben.rol === 'GOZLEMCI') throw kural('YETKI', 'Gözlemci değişiklik yapamaz'); }
function idKontrol(id) { if (!/^[A-Za-z0-9-]{8,60}$/.test(String(id || ''))) throw kural('VERI', 'Kimlik geçersiz'); }
function metin(x, en) { return String(x === undefined || x === null ? '' : x).trim().substring(0, en); }
function bugun() { return Utilities.formatDate(new Date(), SAAT_DILIMI, 'yyyy-MM-dd'); }

function gunKontrol(g) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(String(g)) || isNaN(new Date(g + 'T00:00:00Z').getTime())) throw kural('VERI', 'Tarih geçersiz');
}
function gunEkle(g, n) { return new Date(new Date(g + 'T00:00:00Z').getTime() + n * 86400000).toISOString().substring(0, 10); }
function gunYaz(g) { return g.substring(8, 10) + '.' + g.substring(5, 7) + '.' + g.substring(0, 4); }

function kodUret() {
  var harfler = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789', ham = Utilities.getUuid() + Utilities.getUuid() + Date.now();
  var b = Utilities.computeDigest(Utilities.DigestAlgorithm.SHA_256, ham), kod = '';
  for (var i = 0; i < 12; i++) kod += harfler.charAt((b[i] + 256) % 32);
  return kod;
}

function ozet(m) {
  return Utilities.base64EncodeWebSafe(Utilities.computeDigest(Utilities.DigestAlgorithm.SHA_256, m, Utilities.Charset.UTF_8));
}
