package dev.noctra

import org.junit.Test
import org.junit.Assert.*
import javax.crypto.AEADBadTagException

class VaultTest {
 val password="correct horse test only"
 val plain="example journal".toByteArray()
 @Test(expected=IllegalArgumentException::class) fun rejectDuplicates(){
  val n=Night(start=0,finish=100,slot=null)
  Archive(2,listOf(n,n),emptyList(),emptyList()).validate()
 }
 @Test(expected=IllegalArgumentException::class) fun rejectActive(){
  Archive(2,listOf(Night(start=0)),emptyList(),emptyList()).validate()
 }
 @Test(expected=IllegalArgumentException::class) fun boundedInput(){
  ByteArray(100).inputStream().bounded(99)
 }
 @Test fun legacyArchive(){
  val data="""{"version":1,"nights":[],"events":[],"entries":[{"id":"a","title":"Story","body":"Sea","tags":"","at":100,"mood":3}]}"""
  val e=decodeArchive(data.toByteArray()).entries.single()
  assertEquals("",e.notes)
  assertEquals("Sea",e.body)
 }
 @Test fun roundTrip(){
  val encrypted=Vault.pack(plain,password)
  assertArrayEquals(plain,Vault.unpack(encrypted,password))
  assertFalse(encrypted.contentEquals(Vault.pack(plain,password)))
 }
 @Test(expected=AEADBadTagException::class) fun wrongKey(){
  Vault.unpack(Vault.pack(plain,password),"another passphrase")
 }
 @Test(expected=AEADBadTagException::class) fun corruption(){
  val bytes=Vault.pack(plain,password)
  bytes[30]=(bytes[30].toInt() xor 1).toByte()
  Vault.unpack(bytes,password)
 }
}
