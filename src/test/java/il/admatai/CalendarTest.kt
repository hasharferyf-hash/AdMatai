package il.admatai

import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[33])
class CalendarTest {
    fun next(d:String,r:Rules=Rules())=r.resolve(LocalDate.parse(d),1,true,::holiday).toString()
    @Test fun pesach()=assertEquals("2025-04-14",next("2025-04-10"))
    @Test fun middle()=assertEquals("2025-04-20",next("2025-04-10",Rules(middle=true)))
    @Test fun rosh()=assertEquals("2025-09-25",next("2025-09-22"))
    @Test fun eve()=assertEquals("2025-09-25",next("2025-09-21",Rules(eve=true)))
    @Test fun israel(){
        listOf("04-13","04-19","06-02","09-23","09-24","10-02","10-07","10-14").forEach {
            assertEquals(it,1,holiday(LocalDate.parse("2025-$it")))
        }
        assertEquals(0,holiday(LocalDate.parse("2025-06-03")))
    }
}
