package dev.noctra
import org.junit.Test
import org.junit.Assert.*
import java.time.ZoneOffset

class EngineTest {
 val engine=Engine(zone=ZoneOffset.UTC)
 fun replay(vararg rows:Pair<Int,String>)=engine.replay(rows.map{Signal(it.first*MIN,it.second)},900*MIN)
 @Test fun interrupted(){
  val e=replay(0 to "off",32 to "on",90 to "unlock",92 to "off",400 to "unlock",410 to "interaction").single()
  assertEquals(0L,e.start)
  assertEquals(30*MIN,e.detected)
  assertEquals(400*MIN,e.end)
  assertEquals(listOf(90*MIN..92*MIN),e.checks)
 }
 @Test fun missing(){assertTrue(replay(0 to "off",45 to "gap",60 to "unlock",80 to "interaction").isEmpty())}
 @Test fun screenOnly(){assertTrue(replay(0 to "off",400 to "on").isEmpty())}
 @Test fun daylight(){assertTrue(replay(600 to "off",700 to "unlock",720 to "interaction").isEmpty())}
 @Test fun short(){assertTrue(replay(0 to "off",29 to "unlock",80 to "interaction").isEmpty())}
}
