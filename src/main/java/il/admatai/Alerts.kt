package il.admatai

import android.app.*
import android.content.*
import androidx.work.*
import java.time.*
import java.util.concurrent.TimeUnit

private const val CHANNEL="dates"
private val Context.manager get()=getSystemService(NotificationManager::class.java)
fun Context.allowed():Boolean {
    manager.createNotificationChannel(NotificationChannel(CHANNEL,"תזכורות",NotificationManager.IMPORTANCE_DEFAULT))
    return manager.areNotificationsEnabled() && manager.getNotificationChannel(CHANNEL).importance!=0
}
fun Context.schedule(i:Item,replace:Boolean=true) {
    val wm=WorkManager.getInstance(this)
    if(!i.eligible(i.version)){
        wm.cancelUniqueWork(i.id)
        return
    }
    val delay=Duration.between(Instant.now(),i.alarm(ZoneId.systemDefault())).toMillis()
    if(delay <= -21600000L || i.due<LocalDate.now()) { wm.cancelUniqueWork(i.id); return }
    val job=OneTimeWorkRequest.Builder(Alert::class.java)
        .setInputData(Data.Builder().putString("id",i.id).putLong("v",i.version).build())
        .setInitialDelay(delay.coerceAtLeast(0),TimeUnit.MILLISECONDS).build()
    wm.enqueueUniqueWork(i.id,if(replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,job)
}
fun Context.change(i:Item,remove:Boolean=false):Boolean=synchronized(store){
    val current=store.get(i.id)
    // Reject writes from stale activities, including a form left open across deletion.
    if (if(remove) current?.version!=i.version else (current?.version ?: 0L) != i.version-1) return false
    if(remove) store.delete(i.id) else store.save(i)
    manager.cancel(i.id,1)
    schedule(if(remove) i.copy(done=true) else i)
    true
}
fun Context.recover()=synchronized(store){
    store.all().filter { it.eligible(it.version) }.forEach { schedule(it) }
}
class ClockChange:BroadcastReceiver(){
    override fun onReceive(c:Context,intent:Intent)=c.recover()
}
class Alert(c:Context,p:WorkerParameters):Worker(c,p) {
    override fun doWork():Result {
        val id=inputData.getString("id") ?: return Result.success()
        val early=applicationContext.dispatch(id,inputData.getLong("v",-1),ZonedDateTime.now())
        return if(early) Result.retry() else Result.success()
    }
}

// A true result means the local alarm is still in the future after a clock change.
fun Context.dispatch(id:String,version:Long,now:ZonedDateTime,
    enabled:()->Boolean={allowed()}, post:(Item,Notification)->Unit={i,n->manager.notify(i.id,1,n)}
):Boolean=synchronized(store){
    val i=store.get(id) ?: return false
    if(!i.eligible(version)) return false
    val late=Duration.between(i.alarm(now.zone),now.toInstant())
    if(late.isNegative) return true
    if(late.toHours()>=6 || i.due<now.toLocalDate() || !enabled()) return false
    val tap=PendingIntent.getActivity(this,0,Intent(this,Main::class.java)
        .setAction(i.id),PendingIntent.FLAG_IMMUTABLE)
    val notice=Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.bell)
        .setContentTitle(i.title).setContentText(i.due.pretty()).setContentIntent(tap)
        .setAutoCancel(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE).build()
    store.save(i.copy(sent=true))
    try { post(i,notice) } catch(_:SecurityException){ store.save(i) }
    false
}

class DatesApp:Application(), Configuration.Provider {
    val database by lazy { Store(this) }
    override val workManagerConfiguration get()=Configuration.Builder().build()
}
