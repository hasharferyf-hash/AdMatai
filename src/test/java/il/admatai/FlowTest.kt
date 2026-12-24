package il.admatai

import android.content.Intent
import android.view.View
import android.widget.*
import androidx.core.view.descendants
import androidx.work.*
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[33],qualifiers="en-rUS-w320dp-h640dp")
class FlowTest {
    fun Main.click(s:String)=page.descendants.filterIsInstance<TextView>().first{it.text.toString()==s}.performClick()
    @Test fun incoming(){
        val message="  日本語 📦 תוך 7 ימי עסקים\n"
        val send=Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,message)
        val a=Robolectric.buildActivity(Main::class.java,send).setup().get()
        assertEquals(View.LAYOUT_DIRECTION_RTL,a.root.layoutDirection)
        assertEquals(320,a.resources.configuration.screenWidthDp)
        assertTrue(a.store.all().isEmpty())
        a.page.descendants.filterIsInstance<EditText>().first().setText("חבילה")
        a.click("שמירת המועד")
        val i=a.store.all().single()
        assertEquals(message,i.source)
        assertEquals(2,i.mode)
        assertEquals(7,i.n)
        assertEquals(i,Store(a).use { it.all().single() })
        a.detail(i)
        a.click("סימון כהושלם")
        assertTrue(a.store.get(i.id)!!.done)
        a.detail(a.store.get(i.id)!!)
        a.click("פתיחה מחדש")
        assertFalse(a.store.get(i.id)!!.done)
        a.change(a.store.get(i.id)!!,true)
        assertNull(a.store.get(i.id))
    }
    @Test fun chooseBeforeSave(){
        val send=Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT,"מחר או בעוד 3 ימים")
        val a=Robolectric.buildActivity(Main::class.java,send).setup().get()
        a.page.descendants.filterIsInstance<EditText>().first().setText("בחירה")
        a.click("שמירת המועד")
        assertTrue(a.store.all().isEmpty())
        assertTrue(a.page.descendants.filterIsInstance<TextView>().any { "נמצאו כמה" in it.text })
    }
    @Test fun manualEdit(){
        val a=Robolectric.buildActivity(Main::class.java).setup().get()
        a.form()
        a.page.descendants.filterIsInstance<EditText>().first().setText("איסוף")
        a.click("שמירת המועד")
        val item=a.store.all().single()
        a.detail(item)
        a.click("עריכה")
        a.page.descendants.filterIsInstance<EditText>().first().setText("איסוף חבילה")
        a.click("שמירת המועד")
        val edited=a.store.all().single()
        assertEquals(item.id,edited.id)
        assertEquals(item.version+1,edited.version)
        assertEquals("איסוף חבילה",edited.title)
        assertEquals(item.due,edited.due)
    }
    @Test fun launcher(){
        val a=Robolectric.buildActivity(Main::class.java).setup().get()
        a.root.measure(View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(640,View.MeasureSpec.EXACTLY))
        a.root.layout(0,0,320,640)
        assertTrue(a.page.width in 1..320)
        a.root.descendants.filterIsInstance<TextView>().first { "מועד חדש" in it.text }.performClick()
        assertTrue(a.page.descendants.filterIsInstance<EditText>().count()>=2)
        a.home()
        a.click("הגדרות")
        a.page.descendants.filterIsInstance<CheckBox>().first().toggle()
        a.click("שמירת הגדרות")
        assertTrue(7 in Store(a).use { it.settings.rules.off })
    }
    @Test fun reminders(){
        val a=Robolectric.buildActivity(Main::class.java).setup().get()
        val i=Item(title="demo",due=LocalDate.now().plusDays(2),offset=1)
        val wm=WorkManager.getInstance(a)
        fun active()=wm.getWorkInfosForUniqueWork(i.id).get(10,java.util.concurrent.TimeUnit.SECONDS).count{!it.state.isFinished}
        a.change(i)
        assertEquals(1,active())
        a.change(i.copy(version=2))
        assertEquals(1,active())
        assertFalse(a.store.get(i.id)!!.eligible(1))
        assertFalse(i.copy(sent=true).eligible(1))
        a.change(i.copy(done=true,version=3))
        assertEquals(0,active())
        a.change(i.copy(due=LocalDate.now().minusDays(2),version=4))
        assertEquals(0,active())
        a.change(a.store.get(i.id)!!,true)
    }
}
