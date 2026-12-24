package com.santiyetakip.app.veri

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Bekleyen(val no: Long, val veri: String)
data class BekleyenEk(val id: String, val tablo: String, val sahip: String, val mime: String)
data class Ret(val no: Long, val veri: String, val mesaj: String)

/** Telefondaki kopya: sunucudan gelen veriler, gönderilmeyi bekleyenler ve ayarlar. */
interface Depo {
    fun nesneler(tablo: String): List<String>
    fun nesneYaz(tablo: String, nesneler: Map<String, String>)
    fun tabloSil(tablo: String)
    fun kuyruk(): List<Bekleyen>
    fun kuyrugaEkle(veri: String): Long
    fun kuyruktanSil(no: Long)
    fun ekKuyrugu(): List<BekleyenEk>
    fun ekEkle(ek: BekleyenEk)
    fun ekSil(id: String)
    fun retler(): List<Ret>
    fun retEkle(veri: String, mesaj: String)
    fun retSil(no: Long)
    fun ayar(ad: String): String?
    fun ayarYaz(ad: String, deger: String?)
    fun hepsiniSil()
}

class SqliteDepo(context: Context) : SQLiteOpenHelper(context, "santiye.db", null, 1), Depo {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE nesne(tablo TEXT NOT NULL, id TEXT NOT NULL, veri TEXT NOT NULL, PRIMARY KEY(tablo, id))")
        db.execSQL("CREATE TABLE kuyruk(no INTEGER PRIMARY KEY AUTOINCREMENT, veri TEXT NOT NULL)")
        db.execSQL("CREATE TABLE ekkuyruk(id TEXT PRIMARY KEY, tablo TEXT NOT NULL, sahip TEXT NOT NULL, mime TEXT NOT NULL)")
        db.execSQL("CREATE TABLE ret(no INTEGER PRIMARY KEY AUTOINCREMENT, veri TEXT NOT NULL, mesaj TEXT NOT NULL)")
        db.execSQL("CREATE TABLE ayar(ad TEXT PRIMARY KEY, deger TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, eski: Int, yeni: Int) = Unit

    private fun <T> oku(sql: String, vararg arg: String, f: (android.database.Cursor) -> T): List<T> =
        readableDatabase.rawQuery(sql, arg).use { c -> buildList { while (c.moveToNext()) add(f(c)) } }

    override fun nesneler(tablo: String) = oku("SELECT veri FROM nesne WHERE tablo = ?", tablo) { it.getString(0) }

    override fun nesneYaz(tablo: String, nesneler: Map<String, String>) {
        if (nesneler.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            nesneler.forEach { (id, veri) ->
                db.insertWithOnConflict("nesne", null, ContentValues().apply {
                    put("tablo", tablo); put("id", id); put("veri", veri)
                }, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override fun tabloSil(tablo: String) { writableDatabase.delete("nesne", "tablo = ?", arrayOf(tablo)) }

    override fun kuyruk() = oku("SELECT no, veri FROM kuyruk ORDER BY no") { Bekleyen(it.getLong(0), it.getString(1)) }
    override fun kuyrugaEkle(veri: String): Long =
        writableDatabase.insertOrThrow("kuyruk", null, ContentValues().apply { put("veri", veri) })
    override fun kuyruktanSil(no: Long) { writableDatabase.delete("kuyruk", "no = ?", arrayOf(no.toString())) }

    override fun ekKuyrugu() = oku("SELECT id, tablo, sahip, mime FROM ekkuyruk ORDER BY rowid") {
        BekleyenEk(it.getString(0), it.getString(1), it.getString(2), it.getString(3))
    }
    override fun ekEkle(ek: BekleyenEk) {
        writableDatabase.insertWithOnConflict("ekkuyruk", null, ContentValues().apply {
            put("id", ek.id); put("tablo", ek.tablo); put("sahip", ek.sahip); put("mime", ek.mime)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }
    override fun ekSil(id: String) { writableDatabase.delete("ekkuyruk", "id = ?", arrayOf(id)) }

    override fun retler() = oku("SELECT no, veri, mesaj FROM ret ORDER BY no") { Ret(it.getLong(0), it.getString(1), it.getString(2)) }
    override fun retEkle(veri: String, mesaj: String) {
        writableDatabase.insertOrThrow("ret", null, ContentValues().apply { put("veri", veri); put("mesaj", mesaj) })
    }
    override fun retSil(no: Long) { writableDatabase.delete("ret", "no = ?", arrayOf(no.toString())) }

    override fun ayar(ad: String) = oku("SELECT deger FROM ayar WHERE ad = ?", ad) { it.getString(0) }.firstOrNull()
    override fun ayarYaz(ad: String, deger: String?) {
        if (deger == null) writableDatabase.delete("ayar", "ad = ?", arrayOf(ad))
        else writableDatabase.insertWithOnConflict("ayar", null, ContentValues().apply { put("ad", ad); put("deger", deger) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun hepsiniSil() {
        listOf("nesne", "kuyruk", "ekkuyruk", "ret", "ayar").forEach { writableDatabase.delete(it, null, null) }
    }
}
