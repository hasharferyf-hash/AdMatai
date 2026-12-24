package il.admatai

import android.app.*
import android.content.*
import android.content.res.Configuration
import android.graphics.*
import android.os.*
import android.view.*
import android.widget.*
import android.text.InputType
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

val categories=listOf("משלוח","איסוף","תשלום","מבצע","אחר")
val modes=listOf("תאריך ידוע","בעוד ימי לוח","בעוד ימי עסקים")
val reminders=listOf("ללא תזכורת","ביום המועד","יום לפני","3 ימים לפני")
val offsets=listOf(-1,0,1,3)
fun LocalDate.pretty()="יום ${weekdays[dayOfWeek.value-1]}  ·  ‎${format(DateTimeFormatter.ofPattern("dd/MM/yyyy",Locale.US))}"
fun LocalDate.distance()=ChronoUnit.DAYS.between(LocalDate.now(),this)
fun LocalDate.countdown()=when(val d=distance()){
    0L -> "היום"
    1L -> "מחר"
    -1L -> "באיחור של יום"
    else -> if(d<0) "באיחור של ${-d} ימים" else "עוד $d ימים"
}
fun Rules.description()=buildList {
    if(off.isNotEmpty()) add(off.sorted().joinToString(" ו"){weekdays[it-1]})
    if(independence) add("יום העצמאות")
    if(festival) add("חגים")
    if(eve) add("ערבי חג")
    if(middle) add("חול המועד")
    if(closed.isNotEmpty()) add("חריגים ${closed.sorted().joinToString()}")
}.joinToString(" • ").ifEmpty { "אין" } + if(open.isEmpty()) "" else "\nימי עבודה חריגים ${open.sorted().joinToString()}"

class Main:AppCompatActivity(){
    lateinit var page:LinearLayout
    lateinit var root:FrameLayout
    var completed=false
    private var snapshot:((Bundle)->Unit)?=null
    override fun onSaveInstanceState(out:Bundle){
        super.onSaveInstanceState(out)
        out.putBoolean("completed",completed)
        snapshot?.invoke(out)
    }
    fun persist(i:Item,remove:Boolean=false):Boolean {
        if(change(i,remove)) return true
        warn("המועד השתנה או נמחק. פתחו אותו מחדש.")
        home()
        return false
    }
    var back:(()->Unit)?=null
    var refresh:(()->Unit)?=null
    val dark get()=resources.configuration.uiMode and 48 == 32
    fun tone(a:String,b:String)=Color.parseColor(if(dark)b else a)
    val ink get()=tone("#142E46","#E8F2FC")
    val teal get()=tone("#006B60","#79DFCD")
    fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    override fun attachBaseContext(base:Context){
        val cfg=Configuration(base.resources.configuration)
        cfg.setLocale(Locale.forLanguageTag("he-IL"))
        super.attachBaseContext(base.createConfigurationContext(cfg))
    }
    override fun onCreate(state:Bundle?){
        delegate.localNightMode=listOf(-1,1,2)[store.settings.theme]
        super.onCreate(state)
        window.decorView.layoutDirection=View.LAYOUT_DIRECTION_RTL
        onBackPressedDispatcher.addCallback(this,object:OnBackPressedCallback(true){
            override fun handleOnBackPressed(){ back?.invoke() ?: finish() }
        })
        recover()
        val shared=if(intent.action==Intent.ACTION_SEND && intent.type=="text/plain")
            intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() else null
        val target=intent.action?.takeIf { it.length==36 }?.let(store::get)
        intent=Intent(this,Main::class.java)
        completed=state?.getBoolean("completed") ?: false
        val editing=state?.getString("editing")
        val existing=editing?.let(store::get)
        val restored=state?.getString("draft")?.let{Item.read(org.json.JSONObject(it))}
        when {
            restored!=null && (editing==null || existing?.version==restored.version) ->
                form(existing,restored=restored,saved=state)
            state!=null -> state.getString("detail")?.let(store::get)?.let(::detail) ?: home()
            shared!=null -> form(shared=shared)
            target!=null -> detail(target)
            else -> home()
        }
    }
    override fun onResume(){super.onResume();refresh?.invoke()}
    fun screen(title:String,onBack:(()->Unit)?=null){
        snapshot=null
        back=onBack
        refresh=null
        root=FrameLayout(this).apply {
            layoutDirection=View.LAYOUT_DIRECTION_RTL
            setOnApplyWindowInsetsListener { v,w ->
                v.setPadding(w.systemWindowInsetLeft,w.systemWindowInsetTop,w.systemWindowInsetRight,w.systemWindowInsetBottom)
                w
            }
        }
        page=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(18),dp(14),dp(18),dp(110))
        }
        root.addView(ScrollView(this).apply { isVerticalScrollBarEnabled=false;addView(page) })
        setContentView(root)
        if(onBack!=null) button("→  חזרה"){onBack()}.apply {
            layoutParams.width=ViewGroup.LayoutParams.WRAP_CONTENT
            strokeWidth=0
            insetTop=0;insetBottom=0
            minimumHeight=dp(48)
            setPadding(0,0,0,0)
        }
        label(title,30,true)
    }
    fun <T:View> add(v:T,parent:LinearLayout=page):T {
        parent.addView(v,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(6)})
        return v
    }
    fun label(s:String,size:Int=16,bold:Boolean=false,color:Int=ink,parent:LinearLayout=page)=
        add(TextView(this).apply{
            text=s; textSize=size.toFloat(); setTextColor(color)
            if(bold) setTypeface(Typeface.DEFAULT,Typeface.BOLD)
            setPadding(0,dp(4),0,dp(4))
            textDirection=View.TEXT_DIRECTION_FIRST_STRONG_RTL
            textAlignment=View.TEXT_ALIGNMENT_VIEW_START
        },parent)
    fun button(s:String,primary:Boolean=false,action:()->Unit)=add(MaterialButton(this,null,
        if(primary) com.google.android.material.R.attr.materialButtonStyle else com.google.android.material.R.attr.materialButtonOutlinedStyle).apply{
        text=s; isAllCaps=false; minimumHeight=dp(56); setSingleLine(false)
        setOnClickListener { action() }
    })
    fun input(name:String,value:String=""):EditText {
        val caption=label(name,15,true)
        return add(EditText(this).apply{
            id=View.generateViewId(); caption.labelFor=id; minimumHeight=dp(50)
            setText(value); setTextColor(ink); textSize=17f
            textDirection=View.TEXT_DIRECTION_FIRST_STRONG_RTL
            importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO
        })
    }
    fun pick(title:String,list:List<String>,selected:Int,action:(Int)->Unit){
        MaterialAlertDialogBuilder(this).setTitle(title).setSingleChoiceItems(list.toTypedArray(),selected){
            dialog,i->dialog.dismiss();action(i)
        }.show()
    }
    fun date(d:LocalDate,action:(LocalDate)->Unit){
        DatePickerDialog(this,{_,y,m,day->action(LocalDate.of(y,m+1,day))},d.year,d.monthValue-1,d.dayOfMonth).show()
    }
    fun time(t:LocalTime,action:(LocalTime)->Unit){
        TimePickerDialog(this,{_,h,m->action(LocalTime.of(h,m))},t.hour,t.minute,true).show()
    }
    fun warn(s:String)=Toast.makeText(this,s,Toast.LENGTH_LONG).show()
    fun home(){
        screen("עד מתי?")
        label(LocalDate.now().pretty(),16,true,teal)
        val row=add(LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL })
        fun tab(title:String,action:()->Unit){
            val b=button(title,action=action)
            page.removeView(b)
            row.addView(b,LinearLayout.LayoutParams(0,-2,1f).apply {marginEnd=dp(4)})
        }
        tab(if(completed)"פעילים" else "הושלמו"){completed=!completed;home()}
        tab("הגדרות"){settings()}
        val searchRow=add(LinearLayout(this).apply {
            gravity=Gravity.CENTER_VERTICAL
            orientation=LinearLayout.HORIZONTAL
        })
        val caption=TextView(this).apply {
            text="חיפוש";setTextColor(teal);textSize=16f
            setPadding(0,0,dp(10),0)
        }
        searchRow.addView(caption)
        val search=EditText(this).apply {
            id=View.generateViewId()
            caption.labelFor=id
            textSize=16f;setSingleLine();minimumHeight=dp(48)
            importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO
        }
        searchRow.addView(search,LinearLayout.LayoutParams(0,-2,1f))
        searchRow.visibility=if(store.all().none { it.done==completed }) View.GONE else View.VISIBLE
        page.setPadding(dp(18),dp(14),dp(18),dp(12))
        (root.getChildAt(0).layoutParams as FrameLayout.LayoutParams).bottomMargin=dp(88)
        val list=add(LinearLayout(this).apply{orientation=LinearLayout.VERTICAL})
        fun render(){
            list.removeAllViews()
            val q=search.text.toString().trim()
            val items=store.all().filter { it.done==completed && (it.title.contains(q,true)||it.source.contains(q,true)) }.sortedBy { it.due }
            if(items.isEmpty()){
                label(when { q.isNotEmpty()->"לא נמצאו תוצאות";completed->"עדיין אין מועדים שהושלמו";else->"מה חשוב לזכור?" },22,true,ink,list)
                if(!completed && q.isEmpty()) label("אפשר לשתף הודעה ישירות לכאן או להוסיף מועד ידנית.",17,false,ink,list)
            }
            var current=""
            for(i in items){
                val d=i.due.distance()
                val section=when {completed->"הושלמו";d<0->"עבר המועד";d<=7->"בקרוב";else->"בהמשך"}
                if(current!=section){label(section,20,true,ink,list);current=section}
                val card=add(MaterialCardView(this).apply {
                    radius=dp(20).toFloat();cardElevation=0f;strokeWidth=0
                    setCardBackgroundColor(tone("#FFFFFF","#1B3042"))
                    isFocusable=true;setOnClickListener { detail(i) }
                },list)
                val body=LinearLayout(this).apply{
                    orientation=LinearLayout.VERTICAL;setPadding(dp(18),dp(9),dp(18),dp(14))
                }
                card.addView(body)
                val accent=when { completed || d>3 ->teal;d<0->tone("#AB2633","#FFADB4");else->tone("#935400","#FFD18B") }
                label(if(completed)"✓ הושלם" else i.due.countdown(),16,true,accent,body)
                label(i.title,21,true,ink,body).maxLines=3
                label(categories[i.category]+"  •  "+i.due.pretty(),15,false,ink,body)
            }
        }
        search.doAfterTextChanged { render() }
        refresh=::render
        render()
        root.addView(ExtendedFloatingActionButton(this).apply{
            text="＋  מועד חדש";isAllCaps=false;minimumHeight=dp(56)
            setBackgroundColor(teal);setTextColor(tone("#FFFFFF","#00382F"))
            setOnClickListener { form() }
        },FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM or Gravity.END).apply{setMargins(dp(18),0,dp(18),dp(18))})
    }
    fun form(old:Item?=null,shared:String="",restored:Item?=null,saved:Bundle?=null){
        screen(if(old==null)"מועד חדש" else "עריכת מועד"){if(old==null)home() else detail(old)}
        var draft=restored ?: old ?: Item(source=shared,prefs=store.settings)
        var ambiguous=saved?.getBoolean("ambiguous") ?: false
        val title=input("כותרת",draft.title)
        lateinit var category:MaterialButton
        category=button("קטגוריה  •  "+categories[draft.category]){
            pick("קטגוריה",categories,draft.category){draft=draft.copy(category=it);category.text="קטגוריה  •  "+categories[it]}
        }
        val source=input("הודעה מקורית (לא חובה)",draft.source).apply { minLines=2;maxLines=7 }
        lateinit var update:()->Unit
        lateinit var duration:EditText
        lateinit var suggestions:TextView
        fun infer(auto:Boolean){
            val options=proposals(source.text.toString(),draft.start)
            fun applyMatch(m:Match){
                ambiguous=false
                draft=draft.copy(mode=when{m.date!=null->0;m.business->2;else->1},due=m.date ?: draft.start,n=maxOf(1,m.n))
                duration.setText(draft.n.toString())
                suggestions.text="הצעה לפי ״${m.phrase}״ • יש לבדוק לפני שמירה"
                update()
            }
            when {
                options.isEmpty()->{ambiguous=false;suggestions.text="לא זוהה מועד. אפשר לבחור תאריך ידנית."}
                options.size==1->applyMatch(options.first())
                else->{
                    ambiguous=true
                    suggestions.text="נמצאו כמה אפשרויות. בחרו הצעה או הגדירו מועד ידנית."
                    if(!auto) pick("איזה מועד לשמור?",options.map {
                        val d=it.date ?: draft.prefs.rules.resolve(draft.start,it.n,it.business,::holiday)
                        it.phrase+"\n"+d.pretty()
                    },-1){applyMatch(options[it])}
                }
            }
        }
        button("זיהוי תאריכים מההודעה"){infer(false)}
        suggestions=label(saved?.getString("suggestions") ?: "",15,false,teal)
        source.doAfterTextChanged { suggestions.visibility=0;suggestions.text="לזיהוי מחדש לחצו על הכפתור" }
        label("חישוב המועד",21,true)
        val start=button(""){date(draft.start){draft=draft.copy(start=it);update()
            if(draft.mode==0 && suggestions.text.isNotEmpty()) suggestions.text="לזיהוי מחדש לפי תאריך הבסיס לחצו על הכפתור"
        }}
        val mode=button(""){pick("בחירת חישוב",modes,draft.mode){ambiguous=false;draft=draft.copy(mode=it);update()}}
        val known=button(""){date(draft.due){ambiguous=false;draft=draft.copy(due=it);update()}}
        duration=input("מספר ימים לחישוב יחסי",saved?.getString("duration") ?: draft.n.toString()).apply {
            inputType=InputType.TYPE_CLASS_NUMBER
        }
        val caption=page.getChildAt(page.childCount-2)
        val rules=label("",15)
        if(old!=null) button("חישוב מחדש לפי ההגדרות הנוכחיות"){
            draft=draft.copy(prefs=draft.prefs.copy(rules=store.settings.rules));update()
        }
        val preview=label("",20,true,teal)
        page.removeView(preview)
        page.addView(preview,page.indexOfChild(suggestions)+1)
        preview.setPadding(dp(14),dp(12),dp(14),dp(12))
        preview.background=android.graphics.drawable.GradientDrawable().apply{
            cornerRadius=dp(18).toFloat()
            setColor(tone("#D9F4EF","#173B40"))
        }
        label("תזכורת",21,true)
        val reminder=button(""){
            pick("מתי להזכיר?",reminders,offsets.indexOf(draft.offset)){
                draft=draft.copy(offset=offsets[it])
                if(it!=0 && Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)
                    requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"),12)
                update()
            }
        }
        val hour=button(""){time(draft.prefs.time){draft=draft.copy(prefs=draft.prefs.copy(time=it));update()}}
        val state=label("",15)
        fun result():LocalDate? {
            if(draft.mode==0) return draft.due
            val n=duration.text.toString().toIntOrNull()?.takeIf{ it in 1..3650 } ?: return null
            return runCatching {draft.prefs.rules.resolve(draft.start,n,draft.mode==2,::holiday)}.getOrNull()
        }
        update={
            start.text="תאריך בסיס  •  "+draft.start.pretty()
            mode.text=modes[draft.mode]
            known.text="בחירת תאריך  •  "+draft.due.pretty()
            known.visibility=if(draft.mode==0)0 else 8
            duration.visibility=if(draft.mode==0)8 else 0;caption.visibility=duration.visibility
            rules.text=when(draft.mode){
                0->"תאריך ישיר, ללא דילוגים"
                1->"יום הבסיס אינו נספר. כולל סופי שבוע וחגים."
                else->"יום הבסיס אינו נספר. מדלגים על "+draft.prefs.rules.description()
            }
            val d=result()
            suggestions.visibility=if(suggestions.text.isEmpty())8 else 0
            preview.text=if(ambiguous)"נדרשת בחירה בין המועדים" else d?.let { "המועד המוצע\n"+it.pretty() } ?: "יש להזין 1 עד 3650 ימים"
            reminder.text=reminders[offsets.indexOf(draft.offset)]
            hour.text="שעה  •  ‎"+draft.prefs.time
            hour.visibility=if(draft.offset<0)8 else 0
            state.text=when{
                draft.offset<0->""
                draft.done->"המועד הושלם. התזכורת מושבתת."
                !allowed()->"ההתראות חסומות. אפשר לאפשר אותן בהגדרות המכשיר."
                d!=null && draft.copy(due=d).alarm(ZoneId.systemDefault())<=Instant.now()->"זמן התזכורת כבר עבר. בחרו שעה אחרת או בטלו אותה."
                else->"השעה משוערת לפי הזמן המקומי. חיסכון בסוללה או כיבוי עשויים לעכב התראה."
            }
        }
        duration.doAfterTextChanged { update() }
        button("שמירת המועד",true){
            val d=result()
            val name=title.text.toString().trim()
            val item=draft.copy(title=name,source=source.text.toString(),n=if(draft.mode==0)1 else duration.text.toString().toIntOrNull()?:0,
                due=d ?: draft.due,version=(old?.version ?: 0)+1,sent=false)
            when{
                name.isEmpty()->{title.error="נדרשת כותרת";title.requestFocus()}
                ambiguous->infer(false)
                d==null->warn("יש להזין 1 עד 3650 ימים")
                item.offset>=0 && !item.done && item.alarm(ZoneId.systemDefault())<=Instant.now()->warn("זמן התזכורת עבר. יש לשנות אותו או לבחור ללא תזכורת")
                else->if(persist(item)){completed=item.done;home()}
            }
        }
        snapshot={out->
            val data=draft.copy(title=title.text.toString(),source=source.text.toString()).json().toString()
            if(data.length<=100000){
                out.putString("draft",data)
                out.putString("editing",old?.id)
                out.putString("duration",duration.text.toString().take(30))
                out.putBoolean("ambiguous",ambiguous)
                out.putString("suggestions",suggestions.text.toString())
            }
        }
        if(shared.isNotEmpty()) infer(true)
        refresh=update
        update()
    }
    override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,results:IntArray){
        super.onRequestPermissionsResult(code,permissions,results)
        refresh?.invoke()
    }
    fun detail(i:Item){
        screen(i.title,::home)
        snapshot={it.putString("detail",i.id)}
        label(i.due.pretty(),20,true,teal)
        label(categories[i.category]+" • "+if(i.done)"הושלם" else i.due.countdown(),18,true)
        label(modes[i.mode]+if(i.mode==0)"" else " • ${i.n} ימים מתום ${i.start.pretty()}")
        if(i.mode==2) label("דילוגים • "+i.prefs.rules.description())
        val status=label("")
        refresh={
            val current=store.get(i.id)
            status.text=when{
                i.done->"תזכורת מושבתת לאחר השלמה"
                i.offset<0->reminders[0]
                current?.sent==true->"התזכורת נשלחה"
                !allowed()->"ההתראות חסומות בהגדרות המכשיר"
                i.alarm(ZoneId.systemDefault())<Instant.now()->"זמן התזכורת עבר"
                else->"תזכורת משוערת • "+reminders[offsets.indexOf(i.offset)]+" ב־‎"+i.prefs.time
            }
        }
        refresh?.invoke()
        if(i.source.isNotEmpty()){
            label("ההודעה המקורית",18,true)
            label(i.source).apply {
                setTextIsSelectable(true)
                setPadding(dp(14),dp(12),dp(14),dp(12))
                background=android.graphics.drawable.GradientDrawable().apply{
                    cornerRadius=dp(18).toFloat()
                    setColor(tone("#FFFFFF","#1B3042"))
                }
            }
        }
        button(if(i.done)"פתיחה מחדש" else "סימון כהושלם",true){
            val reopen=i.done && i.offset>=0 && i.alarm(ZoneId.systemDefault())>Instant.now()
            if(!persist(i.copy(done=!i.done,version=i.version+1,offset=if(i.done && !reopen)-1 else i.offset,sent=false)))return@button
            completed=false;home()
        }
        button("עריכה"){form(i)}
        button("שיתוף תקציר"){
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT,i.title+" • "+i.due.pretty()),"שיתוף תקציר"))
        }
        button("מחיקה"){
            MaterialAlertDialogBuilder(this).setTitle("למחוק את המועד והתזכורת?")
                .setNegativeButton("ביטול",null).setPositiveButton("מחיקה"){_,_->if(persist(i,true))home()}.show()
        }
    }
    private val exportFile=registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
    ){uri->
        if(uri!=null) transfer {
            require(uri.scheme=="content")
            val bytes=Backup.encode(store)
            requireNotNull(contentResolver.openOutputStream(uri,"wt")).use { it.write(bytes) }
            onScreen { warn("הגיבוי נשמר") }
        }
    }
    private val importFile=registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ){uri->
        if(uri!=null) transfer {
            require(uri.scheme=="content")
            val backup=requireNotNull(contentResolver.openInputStream(uri)).use(Backup::decode)
            onScreen { confirmRestore(backup) }
        }
    }
    private fun onScreen(action:()->Unit)=runOnUiThread {
        if(!isFinishing && !isDestroyed)action()
    }
    private fun transfer(action:()->Unit){
        Thread {
            try { action() }
            catch(_:Exception){
                onScreen { warn("הפעולה נכשלה. בדקו גישה לקובץ, גרסה, תקינות ומגבלת גודל של 2 מ״ב ו־500 מועדים.") }
            }
        }.start()
    }
    fun confirmRestore(backup:Backup){
        fun restore(defaults:Boolean)=transfer {
            val n=backup.merge(store,defaults)
            onScreen {
                warn("נוספו $n מועדים. דולגו ${backup.entries.size-n} כפילויות.")
                if(defaults)recreate() else home()
            }
        }
        MaterialAlertDialogBuilder(this).setTitle("בקובץ ${backup.entries.size} מועדים")
            .setMessage("להוסיף מועדים חסרים? רשומות קיימות לא ישתנו. מועדים עם אותו מזהה או עם כותרת, תאריך והודעה זהים ידולגו. התזכורות המיובאות יישארו כבויות עד לעריכה. שחזור הגדרות יחליף את ברירות המחדל המקומיות.")
            .setNegativeButton("ביטול",null)
            .setPositiveButton("הוספת מועדים בלבד"){_,_->restore(false)}
            .setNeutralButton("הוספה והחלפת הגדרות"){_,_->restore(true)}
            .show()
    }
    fun settings(){
        screen("הגדרות",::home)
        val original=store.settings
        var prefs=original
        val r=prefs.rules
        label("שינויים יחולו על חישובים חדשים בלבד. במועד קיים אפשר לבחור חישוב מחדש בעריכה.")
        label("ימים שאינם ימי עבודה",21,true)
        fun check(s:String,on:Boolean)=add(CheckBox(this).apply{text=s;isChecked=on;textSize=17f;minimumHeight=dp(48)})
        val off=listOf(7,1,2,3,4,5,6).associateWith {check(weekdays[it-1],it in r.off)}
        label("לוח ישראל",21,true)
        val festival=check("דילוג על ימי חג",r.festival)
        label("ראש השנה, יום כיפור, סוכות ושמיני עצרת, ראשון ושביעי של פסח ושבועות. מועדים נוספים אפשר להוסיף ידנית.",15)
        val independence=check("דילוג על יום העצמאות (משנת 2004)",r.independence)
        val eve=check("דילוג על ערבי חג",r.eve)
        val middle=check("דילוג על חול המועד",r.middle)
        label("תאריכים חריגים",21,true)
        val closed=r.closed.toMutableSet()
        val open=r.open.toMutableSet()
        val dates=label("")
        fun render(){ dates.text="לא עובדים • "+closed.sorted().joinToString().ifEmpty{"אין"}+
            "\nעובדים בכל מקרה • "+open.sorted().joinToString().ifEmpty{"אין"} }
        render()
        button("הוספה או הסרה של חריג"){date(LocalDate.now()){d->
            pick(d.pretty(),listOf("לא עובדים","עובדים בכל מקרה","הסרת חריג"),-1){
                closed.remove(d);open.remove(d)
                if(it==0)closed.add(d) else if(it==1)open.add(d)
                render()
            }
        }}
        lateinit var hour:MaterialButton
        hour=button("שעת תזכורת • ‎"+prefs.time){time(prefs.time){prefs=prefs.copy(time=it);hour.text="שעת תזכורת • ‎"+it}}
        val themes=listOf("לפי המכשיר","בהיר","כהה")
        lateinit var theme:MaterialButton
        theme=button("מראה • "+themes[prefs.theme]){pick("מראה",themes,prefs.theme){prefs=prefs.copy(theme=it);theme.text="מראה • "+themes[it]}}
        button("שמירת הגדרות",true){
            val days=off.filterValues{it.isChecked}.keys
            if(days.size==7)warn("יש להשאיר לפחות יום עבודה אחד")
            else {
                store.settings=prefs.copy(rules=Rules(days,festival.isChecked,eve.isChecked,middle.isChecked,closed,open,independence.isChecked))
                if(prefs.theme!=original.theme)recreate() else home()
            }
        }
        label("גיבוי ושחזור",20,true)
        label("גיבוי כולל נתונים שמורים בלבד. בחרו תיקייה מקומית לשמירה במכשיר. עד 500 מועדים ו־2 מ״ב.",15)
        button("ייצוא גיבוי"){
            MaterialAlertDialogBuilder(this).setTitle("שמירת קובץ פרטי")
                .setMessage("הקובץ אינו מוצפן וכולל את ההודעות המקוריות וההגדרות. כל מי שיקבל גישה יוכל לקרוא אותן. בחירה בשירות ענן עשויה להעלות אליו את הקובץ.")
                .setNegativeButton("ביטול",null)
                .setPositiveButton("בחירת מקום לשמירה"){_,_->
                    try { exportFile.launch("AdMatai-${LocalDate.now()}.json") }
                    catch(_:ActivityNotFoundException){warn("בורר הקבצים אינו זמין")}
                }.show()
        }
        button("שחזור מקובץ"){
            try { importFile.launch(arrayOf("application/json","text/plain","application/octet-stream")) }
            catch(_:ActivityNotFoundException){warn("בורר הקבצים אינו זמין")}
        }
        label("פרטיות ועזרה",20,true)
        label("אפשר לשתף לכאן טקסט ולבדוק את ההצעה לפני שמירה. הנתונים נשמרים במכשיר. עותקי גיבוי נשמרים במקום שבחרתם. שיתוף תקציר כולל כותרת ותאריך בלבד. הסרת האפליקציה מוחקת את הנתונים.\n\nהחישוב הוא הערכה בלבד. כדאי לבדוק את תנאי העסק. אין כאן ייעוץ משפטי. תזכורות עשויות להתעכב או לא להופיע לאחר עצירה כפויה או כיבוי.")
    }
}
