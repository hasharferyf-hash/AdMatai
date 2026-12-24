package il.admatai

import android.content.Intent
import android.widget.EditText
import android.widget.TextView
import androidx.core.view.descendants
import androidx.work.WorkManager
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[33])
class RegressionTest {
    fun main()=Robolectric.buildActivity(Main::class.java).setup().get()
    val zone=ZoneId.of("Asia/Jerusalem")
    val now=ZonedDateTime.of(2026,1,12,9,0,0,0,zone)
    val i=Item(title="חבילה",offset=0,due=now.toLocalDate())
    @Test fun workerPostsOnce(){
        val a=main()
        a.store.save(i)
        var calls=0
        repeat(2){
            assertFalse(a.dispatch(i.id,1,now,{true}){_,n->
                assertEquals(i.title,n.extras.getString("android.title"))
                calls++
            })
        }
        assertEquals(1,calls)
        assertTrue(Store(a).use { it.get(i.id)!!.sent })
    }
    @Test fun workerRejectsOldAndLate(){
        val a=main()
        a.store.save(i.copy(version=2))
        assertFalse(a.dispatch(i.id,1,now,{true}){_,_->fail()})
        assertFalse(a.dispatch(i.id,2,now.plusHours(6),{true}){_,_->fail()})
        assertFalse(a.dispatch(i.id,2,now,{false}){_,_->fail()})
        a.store.delete(i.id)
        assertFalse(a.dispatch(i.id,2,now,{true}){_,_->fail()})
    }
    @Test fun zoneChange(){
        val a=main()
        a.store.save(i)
        val west=now.withZoneSameInstant(ZoneId.of("Europe/London"))
        assertTrue(a.dispatch(i.id,1,west,{true}){_,_->fail()})
        var posted=false
        assertFalse(a.dispatch(i.id,1,west.plusHours(2),{true}){_,_->posted=true})
        assertTrue(posted)
    }
    @Test fun restartAndDelete(){
        val a=main()
        val next=i.copy(due=LocalDate.now().plusDays(3))
        a.store.save(next)
        val wm=WorkManager.getInstance(a)
        fun count()=wm.getWorkInfosForUniqueWork(i.id).get(10,java.util.concurrent.TimeUnit.SECONDS).count{!it.state.isFinished}
        a.recover()
        a.recover()
        assertEquals(1,count())
        assertTrue(a.change(next,true))
        assertEquals(0,count())
        assertFalse(a.change(next.copy(version=2)))
        assertNull(a.store.get(i.id))
    }
    @Test fun staleForm(){
        val a=main()
        a.store.save(i.copy(version=2))
        assertFalse(a.change(i,true))
        assertFalse(a.change(i.copy(title="ישן",version=2)))
        assertEquals(i.title,a.store.get(i.id)!!.title)
    }
    @Test fun recreateSharedDraft(){
        val send=Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,"בעוד 3 ימים")
        val c=Robolectric.buildActivity(Main::class.java,send).setup()
        val edits=c.get().page.descendants.filterIsInstance<EditText>().toList()
        edits.first().setText("ספרים")
        edits.last().setText("8")
        c.recreate()
        val a=c.get()
        a.page.descendants.filterIsInstance<TextView>().first{it.text.toString()=="שמירת המועד"}.performClick()
        val item=a.store.all().single()
        assertEquals("ספרים",item.title)
        assertEquals("בעוד 3 ימים",item.source)
        assertEquals(8,item.n)
        c.recreate()
        assertEquals(1,c.get().store.all().size)
        assertFalse(c.get().page.descendants.filterIsInstance<TextView>().any{it.text.toString()=="שמירת המועד"})
    }
    @Test fun independence(){
        listOf("2018-04-19","2024-05-14","2025-05-01","2026-04-22").forEach{
            assertEquals(it,8,holiday(LocalDate.parse(it)))
        }
        listOf("2018-04-20","2024-05-13","2025-05-03").forEach{
            assertEquals(it,0,holiday(LocalDate.parse(it)))
        }
        val start=LocalDate.parse("2025-04-30")
        assertEquals(start.plusDays(1),Rules().resolve(start,1,true,::holiday))
        assertEquals(start.plusDays(4),Rules(independence=true).resolve(start,1,true,::holiday))
    }
    @Test fun readOldPolicy(){
        val prefs=Prefs(Rules(independence=true),LocalTime.NOON,2)
        val json=prefs.json()
        assertEquals(prefs,Prefs.read(json))
        json.remove("independence")
        assertFalse(Prefs.read(json).rules.independence)
    }
    @Test fun hebrewAmbiguity(){
        assertEquals(listOf(1,2),proposals("מחר או מחרתיים",i.due).map{it.n})
        assertEquals(2,proposals("תוך יומיים",i.due).single().n)
        assertTrue(proposals("order number 12/10",i.due).isEmpty())
    }
}
