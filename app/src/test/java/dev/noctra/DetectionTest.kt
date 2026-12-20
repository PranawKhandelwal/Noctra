package dev.noctra
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test
class DetectionTest{
 private fun run(r:Rules,vararg events:Pair<Int,String>)=Engine(r,ZoneOffset.UTC).replay(events.map{Signal(it.first*MIN,it.second)},23*60*MIN)
 @Test fun autoNapRequiresContext(){
  val r=Rules(naps=true)
  val trace=arrayOf(715 to "interaction",716 to "silent",717 to "lock",720 to "off",760 to "unlock",770 to "interaction")
  assertTrue(run(r,*trace).single().nap)
  assertTrue(run(Rules(),*trace).isEmpty())
  assertTrue(run(r,*trace.drop(1).toTypedArray()).isEmpty())
 }
 @Test fun unattendedPhoneIsNotANap(){
  assertTrue(run(Rules(naps=true),710 to "charging",720 to "off",760 to "unlock",770 to "interaction").isEmpty())
 }
 @Test fun learningAndRollback(){
  val trace=arrayOf(960 to "off",1200 to "unlock",1210 to "foreground")
  assertEquals(960*MIN,run(Rules(weekday=960),*trace).single().start)
  assertTrue(run(Rules(version=1,weekday=960),*trace).isEmpty())
 }
 @Test fun lockScreenActivityCannotWake(){
  assertTrue(run(Rules(),1 to "off",201 to "on",205 to "foreground",220 to "foreground").isEmpty())
 }
 @Test fun mediaIsASoftSignal(){
  val e=run(Rules(),0 to "media",1 to "off",201 to "unlock",215 to "interaction").single()
  assertTrue(e.evidence in 70..99)
 }
}