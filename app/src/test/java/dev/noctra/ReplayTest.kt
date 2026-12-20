package dev.noctra
import org.junit.Test
import org.junit.Assert.*

class ReplayTest {
 private fun post(t:Long,name:String)=Event(at=t,kind="notification",detail=name)
 @Test fun groupingIsPerPackageAndTime(){
  val rows=markers(listOf(post(0,"a"),post(MIN,"b"),post(2*MIN,"a"),post(5*MIN,"a")))
  assertEquals(listOf(2,1,1),rows.map{it.count})
 }
 @Test fun foregroundBoundary(){
  val rows=markers(listOf(Event(at=0,kind="foreground",detail="app"),Event(at=65,kind="background",detail="app")))
  assertEquals(65L,rows.first().until)
 }
 @Test fun noLinkAcrossGap(){
  val rows=markers(listOf(Event(at=0,kind="foreground"),Event(at=1,kind="gap"),Event(at=2,kind="background")))
  assertNull(rows.first().until)
 }
 @Test fun postsRespectWindow(){
  val n=Night(start=1,finish=10,slot=null,zone="UTC")
  val summary=analyze(listOf(n),listOf(post(0,"a"),post(1,"b"),post(9,"b"),post(10,"a")))
  assertEquals(mapOf("b" to 2),summary.posts)
  assertEquals(mapOf(0 to 2),summary.hours)
 }
}