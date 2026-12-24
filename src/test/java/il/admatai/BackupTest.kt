package il.admatai

import android.content.Intent
import android.widget.TextView
import androidx.core.view.descendants
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlertDialog
import java.time.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[33])
class BackupTest {
    private val app get()=RuntimeEnvironment.getApplication()
    private val record=Item(title="איסוף",source="  日本語 📦\nשלום ",offset=1,due=LocalDate.now().minusDays(2))
    private val settings=Prefs(Rules(independence=true,closed=setOf(LocalDate.parse("2026-03-01"))),LocalTime.NOON,2)
    private fun sample():ByteArray {
        app.store.settings=settings
        app.store.save(record)
        return Backup.encode(app.store)
    }
    private fun read(bytes:ByteArray)=Backup.decode(bytes.inputStream())
    private fun invalid(data:ByteArray){
        assertThrows(Exception::class.java){read(data)}
    }
    @Test fun roundTrip(){
        val data=sample()
        assertFalse(data.decodeToString().contains("version"))
        val b=read(data)
        assertEquals(record,b.entries.single())
        assertEquals(settings,b.settings)
        app.store.delete(record.id)
        app.store.settings=Prefs()
        assertEquals(1,b.merge(app.store,true))
        val restored=app.store.all().single()
        assertEquals(record.source,restored.source)
        assertFalse(restored.eligible(restored.version))
        assertEquals(settings,app.store.settings)
        assertEquals(0,b.merge(app.store,false))
    }
    @Test fun keepLocal(){
        val b=read(sample())
        app.store.settings=Prefs()
        val edited=record.copy(title="חדש",version=2)
        app.store.save(edited)
        assertEquals(0,b.merge(app.store,false))
        assertEquals(edited,app.store.all().single())
        assertEquals(Prefs(),app.store.settings)
    }
    @Test fun duplicates(){
        val j=JSONObject(sample().decodeToString())
        val rows=j.getJSONArray("records")
        rows.put(rows.getJSONObject(0))
        rows.put(JSONObject(rows.getJSONObject(0).toString()).put("id",Item().id))
        app.store.delete(record.id)
        assertEquals(1,read(j.toString().toByteArray()).merge(app.store,false))
        assertEquals(1,app.store.all().size)
        rows.put(JSONObject(rows.getJSONObject(0).toString()).put("title","שונה"))
        invalid(j.toString().toByteArray())
    }
    @Test fun corrupt(){
        val data=sample()
        val s=data.decodeToString()
        invalid(data.copyOf(data.size-3))
        invalid(data+byteArrayOf(-1))
        invalid((s+"{}").toByteArray())
        invalid(("{\"schema\":1,"+s.drop(1)).toByteArray())
        for((k,v) in listOf("schema" to 4,"extra" to 1,"records" to "x")){
            invalid(JSONObject(s).put(k,v).toString().toByteArray())
        }
        for((k,v) in listOf("title" to " ","source" to "x".repeat(50001),"mode" to 3,"sent" to "false","category" to 7,"n" to 0,"due" to "2025-02-29","offset" to 4,"id" to "prefs")){
            val j=JSONObject(s)
            j.getJSONArray("records").getJSONObject(0).put(k,v)
            invalid(j.toString().toByteArray())
        }
        assertEquals(record,app.store.all().single())
    }
    @Test fun bounds(){
        invalid(ByteArray(Backup.LIMIT+1))
        val j=JSONObject(sample().decodeToString())
        val rows=j.getJSONArray("records")
        repeat(500){rows.put(rows.getJSONObject(0))}
        invalid(j.toString().toByteArray())
    }
    @Test fun badSettings(){
        val j=JSONObject(sample().decodeToString())
        j.getJSONObject("settings").put("off","1,2,3,4,5,6,7")
        invalid(j.toString().toByteArray())
    }
    @Test fun rollback(){
        val bytes=sample()
        app.store.delete(record.id)
        app.store.settings=Prefs()
        app.store.writableDatabase.execSQL("CREATE TRIGGER refuse BEFORE INSERT ON entries WHEN NEW.id='prefs' BEGIN SELECT RAISE(ABORT,'test'); END")
        try {
            assertThrows(Exception::class.java){ read(bytes).merge(app.store,true) }
            assertTrue(app.store.all().isEmpty())
            assertEquals(Prefs(),app.store.settings)
        } finally {app.store.writableDatabase.execSQL("DROP TRIGGER refuse")}
    }
    @Test fun picker(){
        val a=Robolectric.buildActivity(Main::class.java).setup().get()
        a.settings()
        a.page.descendants.filterIsInstance<TextView>().first{it.text.toString()=="שחזור מקובץ"}.performClick()
        assertEquals(Intent.ACTION_OPEN_DOCUMENT,Shadows.shadowOf(a).nextStartedActivityForResult.intent.action)
    }
}
