package dev.noctra

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class HistoryTest{
 val n=Night(start=0,finish=480*MIN,slot=null)
 @Test fun splitAndMerge(){
  val (first,second)=n.parts(60*MIN)
  assertEquals(first.end(),second.begin())
  assertEquals(60*MIN,first.end())
  assertNotEquals(first.id,second.id)
  val merged=first.merged(second)
  assertEquals(n.end(),merged.end())
  assertEquals(n.begin(),merged.begin())
 }
 @Test(expected=IllegalArgumentException::class) fun noZeroLength(){n.parts(0)}
 @Test(expected=IllegalArgumentException::class) fun noNapMerge(){n.merged(n.copy(start=500*MIN,finish=600*MIN,source="Nap"))}
 @Test(expected=IllegalArgumentException::class) fun noDistantMerge(){n.merged(n.copy(start=1440*MIN,finish=1800*MIN))}
 @Test fun localDate(){
  val instant=Instant.parse("2026-01-01T04:00:00Z").toEpochMilli()
  assertEquals("2025-12-31",n.copy(start=instant-10*MIN,finish=instant,zone="America/New_York").calendarDate().toString())
 }
}