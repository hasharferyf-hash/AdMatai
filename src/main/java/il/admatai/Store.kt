package il.admatai

import android.content.*
import android.database.sqlite.*
import org.json.JSONObject
import java.time.*
import java.util.UUID

data class Prefs(val rules:Rules=Rules(),val time:LocalTime=LocalTime.of(9,0),val theme:Int=0) {
    fun json()=with(rules) {
        JSONObject().put("off",off.joinToString(",")).put("festival",festival).put("eve",eve)
            .put("independence",independence).put("middle",middle).put("closed",closed.joinToString(",")).put("open",open.joinToString(","))
            .put("time",time).put("theme",theme)
    }
    companion object {
        fun read(j:JSONObject):Prefs {
            fun parts(s:String)=j.getString(s).split(',').filter(String::isNotEmpty)
            return Prefs(Rules(parts("off").map(String::toInt).toSet(),j.getBoolean("festival"),
                j.getBoolean("eve"),j.getBoolean("middle"),parts("closed").map(LocalDate::parse).toSet(),
                parts("open").map(LocalDate::parse).toSet(),j.optBoolean("independence",false)),LocalTime.parse(j.getString("time")),j.getInt("theme"))
        }
    }
}

data class Item(
    val id:String=UUID.randomUUID().toString(),val title:String="",val source:String="",val category:Int=4,
    val start:LocalDate=LocalDate.now(),val mode:Int=0,val n:Int=1,val due:LocalDate=start,
    val prefs:Prefs=Prefs(),val offset:Int=-1,val done:Boolean=false,val version:Long=1,val sent:Boolean=false
) {
    fun json()=JSONObject().put("id",id).put("title",title).put("source",source).put("category",category)
        .put("start",start).put("mode",mode).put("n",n).put("due",due).put("prefs",prefs.json())
        .put("offset",offset).put("done",done).put("version",version).put("sent",sent)
    fun alarm(zone:ZoneId)=due.minusDays(offset.toLong()).atTime(prefs.time).atZone(zone).toInstant()
    fun eligible(v:Long)=version==v && !sent && !done && offset>=0
    companion object {
        fun read(j:JSONObject)=with(j){ Item(getString("id"),getString("title"),getString("source"),
            getInt("category"),LocalDate.parse(getString("start")),getInt("mode"),getInt("n"),
            LocalDate.parse(getString("due")),Prefs.read(getJSONObject("prefs")),getInt("offset"),
            getBoolean("done"),getLong("version"),getBoolean("sent")) }
    }
}

class Store(c:Context):SQLiteOpenHelper(c,"dates.db",null,1) {
    override fun onCreate(db:SQLiteDatabase)=db.execSQL("CREATE TABLE entries (id TEXT PRIMARY KEY, body TEXT NOT NULL)")
    override fun onUpgrade(db:SQLiteDatabase,from:Int,to:Int)=error("Unsupported migration")
    private fun put(id:String,j:JSONObject) {
        writableDatabase.replaceOrThrow("entries",null,ContentValues().apply {
            put("id",id); put("body",j.toString())
        })
    }
    private fun read(id:String)=readableDatabase.rawQuery("SELECT body FROM entries WHERE id=?",arrayOf(id))
        .use { if(it.moveToFirst()) JSONObject(it.getString(0)) else null }
    var settings:Prefs
        get()=read("prefs")?.let(Prefs::read) ?: Prefs()
        set(value)=put("prefs",value.json())
    fun get(id:String)=read(id)?.let(Item::read)
    fun all()=readableDatabase.rawQuery("SELECT body FROM entries WHERE id!='prefs'",null).use {
        buildList { while(it.moveToNext()) add(Item.read(JSONObject(it.getString(0)))) }
    }
    fun save(i:Item)=put(i.id,i.json())
    fun delete(id:String)=writableDatabase.delete("entries","id=?",arrayOf(id))
}
val Context.store:Store get()=(applicationContext as DatesApp).database
