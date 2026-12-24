package il.admatai

import android.graphics.*
import android.view.View
import android.widget.*
import androidx.core.view.descendants
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.io.File
import java.time.*

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=[33],qualifiers="en-rUS-w320dp-h660dp-xhdpi")
class RenderTest {
    fun Main.snap(name:String){
        val w=dp(320)
        val h=dp(660)
        root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY))
        root.layout(0,0,w,h)
        val b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(b)
        window.decorView.background?.let { it.setBounds(0,0,w,h);it.draw(canvas) }
        root.draw(canvas)
        File("build/screens/$name.png").apply { parentFile!!.mkdirs() }.outputStream().use { b.compress(Bitmap.CompressFormat.PNG,100,it) }
        Assert.assertEquals(View.LAYOUT_DIRECTION_RTL,root.layoutDirection)
        Assert.assertTrue(page.width in 1..w)
    }
    @Test fun light(){
        val a=Robolectric.buildActivity(Main::class.java).setup().get()
        a.snap("empty")
        val i=Item(title="איסוף חבילה",source="החבילה מחכה בסניף עד מחר",category=1,due=LocalDate.now().plusDays(1))
        a.store.save(i)
        a.store.save(Item(title="תשלום חשבון מים",category=2,due=LocalDate.now().plusDays(5)))
        a.store.save(Item(title="סיום המבצע",category=3,due=LocalDate.now().plusDays(14)))
        a.home()
        a.snap("home")
        Assert.assertTrue(a.root.getChildAt(0).bottom <= a.root.getChildAt(1).top)
        val search=a.page.descendants.filterIsInstance<EditText>().single()
        search.setText("בסניף")
        Assert.assertTrue(a.page.descendants.filterIsInstance<TextView>().any { it.text.toString()==i.title })
        Assert.assertFalse(a.page.descendants.filterIsInstance<TextView>().any { it.text.toString()=="תשלום חשבון מים" })
        a.form(shared="המשלוח יגיע תוך 7 ימי עסקים")
        a.page.descendants.filterIsInstance<EditText>().first().setText("משלוח ספרים")
        a.snap("share")
        a.form(i)
        a.snap("edit")
    }
    @Test @Config(qualifiers="en-rUS-w320dp-h660dp-night-xhdpi")
    fun dark(){
        RuntimeEnvironment.setFontScale(1.35f)
        val a=Robolectric.buildActivity(Main::class.java).setup().get()
        Assert.assertTrue(a.dark)
        val i=Item(title="איסוף חבילה",source="החבילה מחכה בסניף עד מחר",category=1,due=LocalDate.now().plusDays(1))
        a.store.save(i)
        a.detail(i)
        a.snap("detail")
        a.form(i)
        a.snap("large")
    }
}
