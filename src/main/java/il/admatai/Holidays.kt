package il.admatai

import android.icu.util.*
import java.time.LocalDate

// Noon UTC ties a civil date to the corresponding daytime Hebrew date.
private val calendar=ThreadLocal.withInitial { HebrewCalendar(TimeZone.getTimeZone("UTC")) }
fun holiday(date:LocalDate):Int {
    val c=calendar.get()!!
    c.timeInMillis=date.toEpochDay()*86400000L+43200000L
    val d=c.get(Calendar.DAY_OF_MONTH)
    return when(c.get(Calendar.MONTH)){
        HebrewCalendar.ELUL -> if(d==29) 2 else 0
        HebrewCalendar.TISHRI -> when(d){
            1,2,10,15,22 -> 1
            9,14 -> 2
            21 -> 6
            in 16..20 -> 4
            else -> 0
        }
        HebrewCalendar.NISAN -> when(d){
            15,21 -> 1
            14 -> 2
            20 -> 6
            in 16..19 -> 4
            else -> 0
        }
        HebrewCalendar.IYAR -> {
            // Modern rule since 2004. Infer weekday of 5 Iyar from the current civil date.
            val fifth=date.dayOfWeek.plus(5L-d).value
            val observed=when(fifth){ 5->4; 6->3; 1->6; else->5 }
            if(date.year>=2004 && d==observed) 8 else 0
        }
        HebrewCalendar.SIVAN -> when(d){ 5->2; 6->1; else->0 }
        else -> 0
    }
}
