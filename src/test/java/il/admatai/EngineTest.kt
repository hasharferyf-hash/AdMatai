package il.admatai

import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate

class EngineTest {
    val thu=LocalDate.parse("2025-04-10")
    fun add(n:Int,r:Rules=Rules())=r.resolve(thu,n,true){0}
    @Test fun weekend()=assertEquals(thu.plusDays(3),add(1))
    @Test fun zero()=assertEquals(thu,add(0))
    @Test fun maximum()=assertEquals(thu.plusWeeks(730),add(3650))
    @Test(expected=IllegalArgumentException::class) fun bound(){add(3651)}
    @Test(expected=IllegalArgumentException::class) fun negative(){add(-1)}
    @Test(expected=IllegalArgumentException::class) fun emptyWeek(){add(1,Rules((1..7).toSet()))}
    @Test fun override()=assertEquals(thu.plusDays(1),add(1,Rules(open=setOf(thu.plusDays(1)))))
    @Test fun exclusion()=assertEquals(thu.plusDays(4),add(1,Rules(closed=setOf(thu.plusDays(3)))))
    @Test fun leap()=assertEquals("2024-02-29",Rules().resolve(LocalDate.parse("2024-02-28"),1,false){0}.toString())
    @Test fun malformed()=assertTrue(proposals("31/02/2024 2023-02-29 קוד 12/11 ABC-12/05 תוך 0 ימים",thu).isEmpty())
    @Test fun ambiguous()=assertEquals(3,proposals("מחר או בעוד 3 ימים עד 25/12",thu).size)
    @Test fun omitted()=assertEquals("2026-01-02",proposals("עד 2/1",thu).single().date.toString())
    @Test fun unicode()=assertEquals(7,proposals("日本語 תוך 7 ימי עסקים",thu).single().also { assertTrue(it.business) }.n)
    @Test fun english()=assertEquals(2,proposals("in 2 business days",thu).single().n)
    @Test fun iso()=assertEquals(thu,proposals("2025-04-10",thu).single().date)
    @Test fun words()=assertEquals(3,proposals("תוך שלושה ימים",thu).single().n)
    @Test fun weekday()=assertEquals(thu.plusDays(3),proposals("יום ראשון הבא",thu).single().date)
}
