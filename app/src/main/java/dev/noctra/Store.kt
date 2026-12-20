package dev.noctra

import android.content.*
import android.app.*
import android.app.usage.*
import android.media.AudioManager
import android.os.BatteryManager
import androidx.room.*
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Index
import androidx.work.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.util.UUID
import java.time.ZoneId
import java.util.concurrent.TimeUnit

fun uid()=UUID.randomUUID().toString()
fun now()=System.currentTimeMillis()
fun zone()=ZoneId.systemDefault().id
@Entity(indices=[Index("start"),Index(value=["slot"],unique=true)])
data class Night(@PrimaryKey val id:String=uid(),val start:Long,val finish:Long?=null,val slot:Int?=1,
 val source:String="Manual",val zone:String=zone(),val estimate:Long?=null,val detected:Long?=null,
 val wake:Long?=null,val evidence:Int?=null,val confirmed:Boolean=false,val rejected:Boolean=false,
 val correctedStart:Long?=null,val correctedEnd:Long?=null)
fun Night.begin()=correctedStart?:estimate?:start
fun Night.end()=correctedEnd?:finish?:now()
@Entity(indices=[Index("at")])
data class Event(@PrimaryKey val id:String=uid(),val at:Long=now(),val kind:String,val detail:String="",val origin:String="device",val zone:String=zone())
@Entity
data class Entry(@PrimaryKey val id:String,val title:String,val body:String,val mood:Int,val tags:String,val at:Long=now(),
 @ColumnInfo(defaultValue="0") val vividness:Int=0,
 @ColumnInfo(defaultValue="''") val notes:String="")
@Dao interface Queries{
 @Query("SELECT * FROM Night WHERE rejected=0 ORDER BY start DESC") fun nights():Flow<List<Night>>
 @Query("SELECT * FROM Night WHERE slot=1") suspend fun running():Night?
 @Query("SELECT * FROM Night WHERE start<=:b AND (finish IS NULL OR finish>=:a)") suspend fun matches(a:Long,b:Long):List<Night>
 @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun add(n:Night):Long
 @Delete suspend fun delete(n:Night)
 @Update suspend fun save(n:Night)
 @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun log(vararg events:Event)
 @Query("SELECT * FROM Event WHERE at BETWEEN :a AND :b ORDER BY at") fun events(a:Long,b:Long):Flow<List<Event>>
 @Query("SELECT * FROM Event WHERE at>=:a ORDER BY at") suspend fun since(a:Long):List<Event>
 @Query("DELETE FROM Event WHERE at<:t") suspend fun prune(t:Long)
 @Query("SELECT * FROM Entry ORDER BY at DESC") fun journal():Flow<List<Entry>>
 @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun restore(e:Entry)
 @Upsert suspend fun write(e:Entry)
 @Delete suspend fun remove(e:Entry)
}
val MIGRATION_1_2=object:androidx.room.migration.Migration(1,2){
 override fun migrate(db:androidx.sqlite.db.SupportSQLiteDatabase){
  db.execSQL("ALTER TABLE Entry ADD COLUMN vividness INTEGER NOT NULL DEFAULT 0")
  db.execSQL("ALTER TABLE Entry ADD COLUMN notes TEXT NOT NULL DEFAULT ''")
 }
}
@Database(entities=[Night::class,Event::class,Entry::class],version=2)
abstract class Store:RoomDatabase(){abstract fun queries():Queries}
val Context.app get()=applicationContext as Noctra
val Context.prefs get()=applicationContext.getSharedPreferences("options",Context.MODE_PRIVATE)
fun Context.canReviewUsage()=getSystemService(AppOpsManager::class.java)
 .checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,android.os.Process.myUid(),packageName)==AppOpsManager.MODE_ALLOWED
open class Noctra:Application(){
 open val db by lazy{Room.databaseBuilder(this,Store::class.java,"night.db").addMigrations(MIGRATION_1_2).build()}
 val q get()=db.queries()
 val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
 override fun onCreate(){
  super.onCreate()
  WorkManager.getInstance(this).enqueueUniquePeriodicWork("review",ExistingPeriodicWorkPolicy.KEEP,
   PeriodicWorkRequestBuilder<Review>(30,TimeUnit.MINUTES).build())
  val filter=IntentFilter()
  listOf(Intent.ACTION_SCREEN_ON,Intent.ACTION_SCREEN_OFF,Intent.ACTION_USER_PRESENT,Intent.ACTION_POWER_CONNECTED,
   Intent.ACTION_POWER_DISCONNECTED,Intent.ACTION_TIME_CHANGED,Intent.ACTION_TIMEZONE_CHANGED,AudioManager.RINGER_MODE_CHANGED_ACTION).forEach{filter.addAction(it)}
  registerReceiver(object:BroadcastReceiver(){
   override fun onReceive(c:Context,i:Intent){
    val kind=when(i.action){
     Intent.ACTION_SCREEN_ON->"on"
     Intent.ACTION_SCREEN_OFF->"off"
     Intent.ACTION_USER_PRESENT->"unlock"
     Intent.ACTION_POWER_CONNECTED->"charging"
     Intent.ACTION_POWER_DISCONNECTED->"battery"
     AudioManager.RINGER_MODE_CHANGED_ACTION->if(getSystemService(AudioManager::class.java).ringerMode==2)"normal" else "silent"
     else->"gap"
    }
    val e=Event(kind=kind)
    scope.launch{if(q.running()!=null||prefs.getBoolean("auto",false))q.log(e)}
   }
  },filter)
 }
 suspend fun reconcile(){
  val time=now()
  val active=q.running()
  val from=if(active!=null&&!prefs.getBoolean("auto",false))active.start else time-36*60*MIN
  q.prune(time-prefs.getInt("days",30)*1440*MIN)
  if(!prefs.getBoolean("auto",false)&&active==null)return
  val audio=getSystemService(AudioManager::class.java)
  val battery=getSystemService(BatteryManager::class.java)
  val quiet=audio.ringerMode!=AudioManager.RINGER_MODE_NORMAL||getSystemService(NotificationManager::class.java).currentInterruptionFilter>1
  q.log(Event(at=time,kind=if(quiet)"silent" else "normal"),
   Event(at=time,kind=if(battery.isCharging)"charging" else "battery",detail="${battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)}%"),
   Event(at=time,kind=if(audio.isMusicActive&&!Sounds.playing)"media" else "idleAudio"))
  val usage=if(canReviewUsage())try{
   getSystemService(UsageStatsManager::class.java).queryEvents(from,time)
  }catch(_:SecurityException){null}else null
  if(usage==null&&prefs.getBoolean("auto",false)){
   q.log(Event(id="gap/${time/(30*MIN)}",at=time,kind="gap",detail="Usage history unavailable"))
  }
  val rows=mutableListOf<Event>()
  val item=UsageEvents.Event()
  while(usage!=null&&usage.hasNextEvent()){
   usage.getNextEvent(item)
   val kind=when(item.eventType){
    15->"on";16->"off";17->"lock";18->"unlock";7->"interaction";1->"foreground";2->"background";26,27->"gap";else->continue
   }
   val detail=item.packageName.orEmpty()
   rows+=Event("$kind/${item.timeStamp}/$detail",item.timeStamp,kind,detail,"usage")
  }
  if(rows.isNotEmpty())q.log(*rows.toTypedArray())
  val events=q.since(from)
  val learned=if(prefs.getBoolean("learn",true))q.nights().first().filter{it.start>prefs.getLong("learnSince",0)} else emptyList()
  val rules=Rules(prefs.getInt("idle",30),prefs.getInt("wake",10),prefs.getInt("from",22),prefs.getInt("until",8),
   silent=prefs.getBoolean("silent",true),charging=prefs.getBoolean("charge",true),
   version=if(prefs.getBoolean("v2",true))2 else 1,
   weekday=typical(learned,false),weekend=typical(learned,true),
   naps=prefs.getBoolean("autoNap",false)&&prefs.getBoolean("v2",true),
   minimumEvidence=prefs.getInt("threshold",70))
  val signals=events.map{Signal(it.at,it.kind)}
  if(prefs.getBoolean("auto",false)&&rows.isNotEmpty()){
   for(e in Engine(rules).replay(signals,time))db.withTransaction{
    if(q.matches(e.start,e.end).isEmpty())q.add(Night(start=e.start,finish=e.end,slot=null,source=if(e.nap)"Nap" else "Estimated",estimate=e.start,detected=e.detected,wake=e.end,evidence=e.evidence))
   }
  }
  for(n in q.matches(from,time).filter{it.source=="Manual"&&it.wake==null&&!it.confirmed}){
   val end=n.finish?:time
   val observation=signals.filter{it.at in n.start..end}
   val e=Engine(rules).replay(observation,end,true).firstOrNull()?:continue
   db.withTransaction{
    val current=q.matches(n.start,n.start).find{it.id==n.id}?:return@withTransaction
    if(!current.confirmed&&e.end<=current.end())q.save(current.copy(estimate=e.start,detected=e.detected,wake=e.end,evidence=e.evidence))
   }
  }
 }
}
class Review(c:Context,p:WorkerParameters):CoroutineWorker(c,p){
 override suspend fun doWork()=try{applicationContext.app.reconcile();Result.success()}catch(e:Exception){Result.retry()}
}



