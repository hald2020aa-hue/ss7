package com.beiti.budget

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.room.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.*
import java.security.KeyStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Entity(tableName="encrypted_blocks") data class Block(@PrimaryKey val number:Int,val payload:ByteArray)
@Dao interface Blocks { @Query("SELECT * FROM encrypted_blocks ORDER BY number") suspend fun read():List<Block>; @Query("DELETE FROM encrypted_blocks") suspend fun clear(); @Insert suspend fun insert(rows:List<Block>) }
@Database(entities=[Block::class],version=1,exportSchema=false) abstract class BudgetDb:RoomDatabase(){abstract fun blocks():Blocks}
object Codec {
 val json=Json{ignoreUnknownKeys=false;encodeDefaults=true}
 fun decode(raw:String):Backup { val root=json.parseToJsonElement(raw).jsonObject;return if(root["version"]?.jsonPrimitive?.intOrNull==1) Backup(legacy(root)) else json.decodeFromString<Backup>(raw).also{validateBackup(it)} }
 fun validateBackup(b:Backup):Backup{validate(b.ledger);require(b.receipts.keys==b.ledger.transactions.map{it.receipt}.filter{it.isNotBlank()}.toSet()){"مرفقات ناقصة"};require(b.receipts.values.all{raw->raw.length<=1_000_000&&runCatching{val bytes=java.util.Base64.getDecoder().decode(raw);bytes.size>=4&&bytes[0]==0xff.toByte()&&bytes[1]==0xd8.toByte()}.getOrDefault(false)}){"ملف فاتورة غير صالح"};return b}
 private fun legacy(o:JsonObject):Ledger {
  fun JsonObject.s(k:String)=getValue(k).jsonPrimitive.content
  fun JsonObject.m(k:String)=moneyInput(s(k))
  fun JsonObject.a(k:String)=getValue(k).jsonArray.map{it.jsonObject}
  val t=o.getValue("settings").jsonObject
  val settings=Settings(salary=t.m("salary"),deduction=t.m("deduction"),payday=t.s("payday").toInt(),currency=t.s("currency"),budget=t.getValue("budget").jsonObject.mapValues{moneyInput(it.value.jsonPrimitive.content)},members=t.getValue("members").jsonArray.map{it.jsonPrimitive.content},reminder=t.getValue("reminder").jsonPrimitive.boolean)
  return validate(Ledger(settings=settings,transactions=o.a("transactions").map{Tx(it.s("id"),it.s("type"),it.m("amount"),it.s("category"),it.s("member"),it.s("note"),it.s("date"),it.s("goalId"))},attendance=o.a("attendance").map{Attendance(it.s("id"),it.s("date"),it.s("status"),it.m("deduction"),it.s("note"))},debts=o.a("debts").map{Debt(it.s("id"),it.s("kind"),it.s("person"),it.m("amount"),it.s("date"),it.s("due"),it.s("note"))},payments=o.a("payments").map{Payment(it.s("id"),it.s("debtId"),it.m("amount"),it.s("date"))},goals=o.a("goals").map{Goal(it.s("id"),it.s("name"),it.m("target"))},salaryReceipts=o.a("salaryReceipts").map{Salary(it.s("id"),it.s("period"),it.s("date"),it.m("amount"))}))
 }
}
private object Crypto {
 private const val alias="beiti_room_v2"
 @Synchronized private fun key(create:Boolean):SecretKey {val ks=KeyStore.getInstance("AndroidKeyStore").apply{load(null)};if(ks.containsAlias(alias))return ks.getKey(alias,null) as SecretKey;check(create){"مفتاح التشفير غير متوفر"};return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply{init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())}.generateKey()}
 fun seal(raw:ByteArray,n:Int,total:Int):ByteArray {val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key(true));val aad=java.nio.ByteBuffer.allocate(8).putInt(n).putInt(total).array();c.updateAAD(aad);return aad+c.iv+c.doFinal(raw)}
 fun open(raw:ByteArray,n:Int,total:Int):ByteArray {require(raw.size>=36);val aad=java.nio.ByteBuffer.allocate(8).putInt(n).putInt(total).array();require(raw.copyOfRange(0,8).contentEquals(aad));val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(false),GCMParameterSpec(128,raw.copyOfRange(8,20)));c.updateAAD(aad);return c.doFinal(raw.copyOfRange(20,raw.size))}
}
class Repository private constructor(private val context:Context){
 private val db=Room.databaseBuilder(context,BudgetDb::class.java,"beiti-v2.db").build()
 private val mutex=Mutex()
 suspend fun load():Backup=mutex.withLock{loadLocked()}
 private suspend fun loadLocked():Backup { val rows=db.blocks().read();if(rows.isEmpty()){val legacy=SecureStore(context).read();val b=if(legacy==null) Backup(Ledger()) else Codec.decode(legacy);saveLocked(b);return b};val out=java.io.ByteArrayOutputStream();rows.forEachIndexed{i,b->require(b.number==i);out.write(Crypto.open(b.payload,i,rows.size))};return Codec.decode(out.toString("UTF-8")) }
 suspend fun save(b:Backup)=mutex.withLock{saveLocked(b)}
 private suspend fun saveLocked(b:Backup){Codec.validateBackup(b);val raw=Codec.json.encodeToString(b).toByteArray(Charsets.UTF_8);require(raw.size<=32_000_000){"البيانات تتجاوز الحد المدعوم"};val chunks=(raw.size+131071)/131072;val rows=(0 until chunks).map{i->Block(i,Crypto.seal(raw.copyOfRange(i*131072,minOf(raw.size,(i+1)*131072)),i,chunks))};db.withTransaction{db.blocks().clear();db.blocks().insert(rows)}}
 companion object{@Volatile private var instance:Repository?=null;fun get(c:Context)=instance?:synchronized(this){instance?:Repository(c.applicationContext).also{instance=it}}}
}
