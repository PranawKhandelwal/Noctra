package dev.noctra

import org.junit.Test
import org.junit.Assert.*
import java.time.*

class ScheduleTest{
 private val s=ScheduleRules(420,540,480,45)
 @Test fun fridayEveningUsesWeekendWake(){
  val now=ZonedDateTime.parse("2026-12-18T21:00Z")
  assertEquals("2026-12-19T01:00Z",s.upcoming(now).toString())
  assertEquals("2026-12-19T00:15Z",s.upcoming(now,s.wind).toString())
 }
 @Test fun oneDayOnly(){
  val now=ZonedDateTime.parse("2026-12-18T21:00Z")
  val changed=s.copy(overrideDay=now.toLocalDate().plusDays(1).toEpochDay(),overrideWake=360)
  assertEquals(now.plusHours(1),changed.upcoming(now))
  assertEquals(s.upcoming(now.plusDays(1)),changed.upcoming(now.plusDays(1)))
 }
 @Test fun springForwardPreservesGoalAndWallWake(){
  val zone=ZoneId.of("America/New_York")
  val night=LocalDate.of(2026,3,7).atTime(19,0).atZone(zone)
  val start=s.upcoming(night)
  assertEquals(9,start.plusHours(8).hour)
  assertEquals(0,start.hour)
 }
 @Test fun fallBackPreservesGoalAndWallWake(){
  val zone=ZoneId.of("America/New_York")
  val night=LocalDate.of(2026,10,31).atTime(19,0).atZone(zone)
  val start=s.upcoming(night)
  assertEquals(9,start.plusHours(8).hour)
  assertEquals(1,start.hour)
 }
}