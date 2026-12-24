package il.admatai

import java.time.*
import java.time.temporal.TemporalAdjusters

data class Rules(
    val off:Set<Int> = setOf(5,6), val festival:Boolean=true,
    val eve:Boolean=false, val middle:Boolean=false,
    val closed:Set<LocalDate> = emptySet(), val open:Set<LocalDate> = emptySet(), val independence:Boolean=false
) {
    fun resolve(start:LocalDate, days:Int, business:Boolean, holiday:(LocalDate)->Int):LocalDate {
        require(days in 0..3650)
        if (!business || days==0) return start.plusDays(days.toLong())
        require((1..7).any { it !in off })
        var left=days
        var d=start
        val excluded=(if(festival) 1 else 0) or (if(eve) 2 else 0) or (if(middle) 4 else 0) or (if(independence) 8 else 0)
        repeat(40000) {
            d=d.plusDays(1)
            if(d in open || (d.dayOfWeek.value !in off && d !in closed &&
                (excluded==0 || holiday(d) and excluded == 0))) {
                if(--left==0) return d
            }
        }
        error("Calendar range exceeded")
    }
}

val weekdays=listOf("שני","שלישי","רביעי","חמישי","שישי","שבת","ראשון")
data class Match(val phrase:String,val date:LocalDate?=null,val n:Int=0,val business:Boolean=false)
private val patterns=Regex("""(?<![\p{L}\d/#_-])(?:\d{4}-\d\d-\d\d|\d{1,2}/\d{1,2}(?:/\d{4})?|מחר|tomorrow|מחרתיים|יומיים|בעוד יומיים|תוך יומיים|יום (?:ראשון|שני|שלישי|רביעי|חמישי|שישי) הבא|(?:תוך|בעוד|in|within)\s+(?:\d{1,4}|שני|שלושה|ארבעה|חמישה|שבעה)\s+(?:ימי\s+עסקים|ימים|(?:business\s+)?days?))(?![\p{L}\d/_-])""",RegexOption.IGNORE_CASE)
private val words=mapOf("שני" to 2,"שלושה" to 3,"ארבעה" to 4,"חמישה" to 5,"שבעה" to 7)

fun proposals(text:String,ref:LocalDate):List<Match> =
    patterns.findAll(text).mapNotNull { hit ->
        val s=hit.value
        val parts=s.lowercase().split(Regex("\\s+"))
        runCatching {
            when {
                '/' in s -> {
                    if(Regex("""(?:order number|מספר הזמנה|order|code|קוד|הזמנה)\s*[:#-]?\s*$""",RegexOption.IGNORE_CASE)
                        .containsMatchIn(text.substring(maxOf(0,hit.range.first-24),hit.range.first))) return@mapNotNull null
                    val p=s.split('/').map(String::toInt)
                    val d=if(p.size==3) LocalDate.of(p[2],p[1],p[0]) else
                        (ref.year..ref.year+8).firstNotNullOf { y ->
                            runCatching { LocalDate.of(y,p[1],p[0]) }.getOrNull()?.takeUnless { it<ref }
                        }
                    Match(s + if(p.size==2) " (שנה מוצעת)" else "",d)
                }
                '-' in s -> Match(s,LocalDate.parse(s))
                s=="מחרתיים" || s.endsWith("יומיים") -> Match(s,n=2)
                parts.size==1 -> Match(s,n=1)
                parts.first()=="יום" -> Match(s,ref.with(TemporalAdjusters.next(DayOfWeek.of(weekdays.indexOf(parts[1])+1))))
                else -> Match(s,n=parts[1].toIntOrNull() ?: words.getValue(parts[1]),
                    business="עסקים" in parts || "business" in parts)
            }
        }.getOrNull()?.takeIf { it.date?.year?.let { y->y in 1900..2100 } ?: (it.n in 1..3650) }
    }.take(12).toList()
