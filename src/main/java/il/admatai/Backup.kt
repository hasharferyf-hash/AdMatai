package il.admatai

import android.util.JsonReader
import android.util.JsonToken
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.time.*
import java.util.UUID

// The UUID identifies only the app record. No job, device, account or OS identifiers.
class Backup private constructor(val settings:Prefs,val entries:List<Item>) {
    companion object {
        const val LIMIT=2*1024*1024
        const val COUNT=500
        private val schema=mapOf("format" to "AdMatai","schema" to 1)
        fun encode(store:Store):ByteArray {
            val root=JSONObject(schema)
            val rows=JSONArray()
            synchronized(store){
                root.put("settings",store.settings.json())
                val items=store.all()
                require(items.size<=COUNT)
                var total=0
                for(i in items){
                    val row=i.json().apply { remove("version") }
                    total+=row.toString().length
                    require(total<=LIMIT)
                    rows.put(row)
                }
            }
            val data=root.put("records",rows).toString().encodeToByteArray(throwOnInvalidSequence=true)
            decode(data.inputStream()) // Never produce a file that this version cannot restore.
            return data
        }

        private fun JsonReader.value(depth:Int):Any {
            require(depth<=4)
            return when(peek()){
                JsonToken.BEGIN_OBJECT -> JSONObject().also { obj->
                    beginObject()
                    while(hasNext()){
                        val name=nextName()
                        require(name.length<=24 && obj.length()<16 && !obj.has(name))
                        obj.put(name,value(depth+1))
                    }
                    endObject()
                }
                JsonToken.BEGIN_ARRAY -> JSONArray().also { rows->
                    require(depth==1)
                    beginArray()
                    while(hasNext()){
                        require(rows.length()<COUNT)
                        rows.put(value(depth+1))
                    }
                    endArray()
                }
                JsonToken.STRING -> nextString().also { require(it.length<=50000 && it.toByteArray().decodeToString()==it) }
                JsonToken.NUMBER -> nextString().toInt()
                JsonToken.BOOLEAN -> nextBoolean()
                else -> error("Invalid value")
            }
        }
        private fun JSONObject.shape(vararg keys:String){
            require(length()==keys.size && keys.all(::has))
        }
        private fun JSONObject.string(key:String)=get(key) as String
        private fun JSONObject.int(key:String)=get(key) as Int
        private fun date(s:String)=LocalDate.parse(s).also{require(it.year in 1900..2250)}
        private fun prefs(j:JSONObject):Prefs {
            j.shape("off","festival","eve","independence","middle","closed","open","time","theme")
            for(k in listOf("festival","eve","middle","independence")) require(j.get(k) is Boolean)
            require(j.int("theme") in 0..2 && j.string("time").matches(Regex("[0-9]{2}:[0-9]{2}")))
            fun parts(k:String):List<String>{
                val text=j.string(k)
                if(text.isEmpty())return emptyList()
                require(text.length<=5500)
                return text.split(',').also { require(it.size<=500 && it.distinct().size==it.size) }
            }
            val off=parts("off")
            require(off.size<7 && off.all { it.length==1 && it[0] in '1'..'7' })
            val closed=parts("closed").map(::date).toSet()
            require(parts("open").map(::date).none { it in closed })
            return Prefs.read(j)
        }
        private fun item(j:JSONObject):Item {
            j.shape("id","title","source","category","start","mode","n","due","prefs","offset","done","sent")
            val id=j.string("id")
            require(UUID.fromString(id).toString()==id)
            require(j.string("title").let { it.isNotBlank() && it.length<=300 })
            j.string("source")
            require(j.int("category") in categories.indices && j.int("mode") in modes.indices)
            require(j.int("n") in 1..3650 && j.int("offset") in offsets)
            require(j.get("done") is Boolean && j.get("sent") is Boolean)
            prefs(j.getJSONObject("prefs"))
            val start=date(j.string("start"))
            val due=date(j.string("due"))
            when(j.int("mode")){
                0 -> require(j.int("n")==1)
                1 -> require(due==start.plusDays(j.int("n").toLong()))
                2 -> require(due.toEpochDay()-start.toEpochDay() in j.int("n").toLong()..40000L)
            }
            return Item.read(j.put("version",1))
        }
        fun decode(input:InputStream):Backup {
            val bytes=ByteArrayOutputStream()
            val buf=ByteArray(8192)
            while(true){
                val n=input.read(buf)
                if(n<0)break
                require(n>0 && bytes.size()+n<=LIMIT)
                bytes.write(buf,0,n)
            }
            val text=bytes.toByteArray().decodeToString(throwOnInvalidSequence=true)
            val root=JsonReader(StringReader(text)).use {
                val obj=it.value(0) as JSONObject
                require(it.peek()==JsonToken.END_DOCUMENT)
                obj
            }
            root.shape("format","schema","settings","records")
            require(schema.all { root.get(it.key)==it.value })
            val rows=root.getJSONArray("records")
            val items=List(rows.length()){ item(rows.getJSONObject(it)) }
            val unique=items.associateBy { it.id }
            require(items.all { unique[it.id]==it })
            return Backup(prefs(root.getJSONObject("settings")),items)
        }
    }
    // Never reuse a job identity from an imported file. Persist the record UUID and advance
    // its revision beyond any work that could have survived a previous local deletion.
    fun merge(store:Store,applySettings:Boolean):Int=synchronized(store){
        val db=store.writableDatabase
        db.beginTransaction()
        try {
            val current=store.all()
            val ids=current.mapTo(hashSetOf()){it.id}
            fun key(i:Item)=Triple(i.title,i.due,i.source)
            val content=current.mapTo(hashSetOf(),::key)
            var added=0
            for(i in entries){
                if(!ids.add(i.id) || !content.add(key(i)))continue
                store.save(i.copy(offset=-1,sent=false,version=System.currentTimeMillis()))
                added++
            }
            if(applySettings)store.settings=settings
            db.setTransactionSuccessful()
            added
        } finally { db.endTransaction() }
    }
}
