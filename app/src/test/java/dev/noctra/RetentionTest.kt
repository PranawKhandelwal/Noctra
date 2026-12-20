package dev.noctra

import org.junit.Assert.*
import org.junit.Test

class RetentionTest{
 @Test fun keepManualAndOtherSchedules(){
  val rows=listOf(Remote("a","Noctra-auto-x-1"),Remote("b","Noctra-auto-y-2"),Remote("c","Noctra-3"),Remote("d","Noctra-auto-x-4"),Remote("e","Noctra-auto-x-5"))
  assertEquals(listOf(rows.last()),automaticCopies(rows,"x",2))
 }
 @Test(expected=IllegalArgumentException::class) fun noEmptyPrefix(){
  automaticCopies(emptyList(),"",2)
 }
}