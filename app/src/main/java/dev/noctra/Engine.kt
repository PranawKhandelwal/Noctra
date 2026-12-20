package dev.noctra

import java.time.*

const val MIN=60000L
enum class Phase { AWAKE,WINDING_DOWN,POSSIBLE_SLEEP,ESTIMATED_ASLEEP,POSSIBLE_INTERRUPTION,POSSIBLE_WAKE_UP,SESSION_COMPLETED,INSUFFICIENT_DATA }
data class Signal(val at:Long,val kind:String)
data class Estimate(val start:Long,val detected:Long,val end:Long,val checks:List<LongRange>,val evidence:Int)
data class Rules(val idle:Int=30,val wake:Int=10,val from:Int=22,val until:Int=8,val silent:Boolean=true,val charging:Boolean=true)
class Engine(val rules:Rules=Rules(),val zone:ZoneId=ZoneId.systemDefault()){
 var phase=Phase.INSUFFICIENT_DATA
 private set
 fun replay(input:List<Signal>,now:Long,manual:Boolean=false):List<Estimate>{
  val results=mutableListOf<Estimate>()
  var off:Long?=null
  var start:Long?=null
  var active:Long?=null
  var quiet:Boolean?=null
  var plugged:Boolean?=null
  var media=false
  var score=0
  val checks=mutableListOf<LongRange>()
  phase=Phase.INSUFFICIENT_DATA
  for((t,k) in input.distinct().filter{it.at<=now}.sortedBy{it.at}+Signal(now,"tick")){
   if(k=="gap"){
    start=null;active=null;off=null;quiet=null;plugged=null;media=false;checks.clear()
    phase=Phase.INSUFFICIENT_DATA
    continue
   }
   val boundary=off
   if(boundary!=null && start==null && t-boundary>=rules.idle*MIN){
    val h=Instant.ofEpochMilli(boundary).atZone(zone).hour
    val night=if(rules.from>rules.until) h>=rules.from || h<rules.until else h in rules.from until rules.until
    val q=quiet.takeIf{rules.silent}
    val p=plugged.takeIf{rules.charging}
    val total=65+(if(q!=null)10 else 0)+(if(p!=null)5 else 0)+(if(manual)10 else 0)
    score=100*(45+(if(night)20 else 0)+(if(q==true)10 else 0)+(if(p==true)5 else 0)+(if(manual)10 else 0)-(if(media)10 else 0))/total
    if((night||manual)&&score>=70){
     start=boundary;phase=Phase.ESTIMATED_ASLEEP
    }
   }
   when(k){
    "silent","normal"->quiet=k=="silent"
    "charging","battery"->plugged=k=="charging"
    "media","idleAudio"->media=k=="media"
    "off","resume"->{
     active?.let{if(start!=null)checks.add(it..t)}
     active=null
     if(off==null)off=t
     phase=if(start==null)Phase.POSSIBLE_SLEEP else Phase.ESTIMATED_ASLEEP
    }
    "unlock","interaction","pause"->{
     off=null
     val s=start
     if(s==null){phase=Phase.AWAKE;continue}
     val a=active
     if(a==null){active=t;phase=Phase.POSSIBLE_INTERRUPTION}
     else if(t-a>=rules.wake*MIN){
      results+=Estimate(s,s+rules.idle*MIN,a,checks.toList(),score)
      checks.clear();start=null;active=null;phase=Phase.SESSION_COMPLETED
     }else phase=Phase.POSSIBLE_WAKE_UP
    }
    "on"->if(start==null&&off==null)phase=Phase.WINDING_DOWN
   }
  }
  return results
 }
}
