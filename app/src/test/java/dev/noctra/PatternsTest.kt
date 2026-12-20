package dev.noctra

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class PatternsTest{
 @Test fun midnightDistance(){assertEquals(20,distance(1430,10))}
 @Test fun unknownIsNotQuiet(){
  val result=activity(listOf(Event(at=10,kind="off"),Event(at=40,kind="gap")),0,60)
  assertEquals(30L,result.observed)
  assertEquals(0L,result.used)
 }
 @Test fun midnightWindow(){
  val start=Instant.parse("2025-10-25T23:30:00Z").toEpochMilli()
  val engine=Engine(zone=ZoneId.of("Europe/Berlin"),rules=Rules(from=21,until=9))
  val e=engine.replay(listOf(Signal(start,"off"),Signal(start+480*MIN,"unlock"),Signal(start+490*MIN,"interaction")),start+500*MIN).single()
  assertEquals(480*MIN,e.end-e.start)
 }
 @Test fun dedup(){
  val e=Engine(zone=ZoneOffset.UTC)
  val one=listOf(Signal(0,"off"),Signal(90*MIN,"unlock"),Signal(100*MIN,"interaction"))
  assertEquals(e.replay(one,101*MIN),e.replay(one+one,101*MIN))
 }
 @Test fun overnightPhoneCheck(){
  val rows=listOf(Event(at=0,kind="off"),Event(at=100,kind="unlock"),Event(at=105,kind="off"))
  val result=activity(rows,0,150)
  assertEquals(5L,result.used)
  assertEquals(150L,result.observed)
 }
}
