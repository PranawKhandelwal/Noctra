package dev.noctra

import androidx.compose.ui.test.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*

class DeviceTest {
 @get:Rule val ui=createAndroidComposeRule<Main>()
 private val app get()=ApplicationProvider.getApplicationContext<Noctra>()

 private fun capture(name:String){
  ui.mainClock.advanceTimeBy(550)
  ui.waitForIdle()
  if(androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("capture")=="true"){
   val image=ui.onRoot().captureToImage().asAndroidBitmap()
   java.io.File(app.cacheDir,"ui-$name.png").outputStream().use{
    check(image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it))
   }
  }
 }
 @Test fun populatedDashboard(){
  check(app is TestApplication)
  val day=java.time.LocalDate.now()
  val nights=listOf(433,420,525,398,468,485,444).mapIndexed{i,minutes->
   val wake=day.minusDays(i.toLong()).atTime(7,5).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
   Night(start=wake-minutes*MIN,finish=wake,slot=null,confirmed=true)
  }
  try{
   runBlocking{nights.forEach{app.q.add(it)}}
   ui.waitUntil(5000){ui.onAllNodesWithText("7h 13m").fetchSemanticsNodes().isNotEmpty()}
   ui.mainClock.advanceTimeBy(1200)
   capture("today")
   button("7h 13m")
   ui.onNodeWithText("Morning report").assertIsDisplayed()
   capture("report")
   ui.onNodeWithContentDescription("Back").performClick()
   ui.onNodeWithText("Insights").performClick()
   ui.onNodeWithText("Average sleep window").assertExists()
   capture("insights")
   button("Calendar")
   capture("calendar")
   ui.onNodeWithText("Relax").performClick()
   capture("sounds")
   ui.onNodeWithText("Journal").performClick()
   capture("journal")
   ui.onNodeWithContentDescription("Settings").performClick()
   capture("settings")
   button("Appearance")
   button("Midnight")
   ui.onNodeWithContentDescription("Back").performScrollTo().performClick()
   ui.onNodeWithContentDescription("Back").performScrollTo().performClick()
   ui.mainClock.advanceTimeBy(2000)
   ui.onNodeWithText("Home").performClick()
   ui.mainClock.advanceTimeBy(1200)
   capture("midnight")
   ui.onNodeWithText("Sleep").performClick()
   capture("sleep")
   app.prefs.edit().putInt("theme",0).apply()
  }finally{
   runBlocking{nights.forEach{app.q.delete(it)}}
  }
 }
 @Test fun uniqueSlotAndRestart()=runBlocking {
  val name="test-${uid()}.db"
  fun open()=Room.databaseBuilder(app,Store::class.java,name).build()
  val db=open()
  try{
   val q=db.queries()
   val ids=(1..8).map{async(Dispatchers.IO){q.add(Night(start=now()))}}.awaitAll()
   Assert.assertEquals(1,ids.count{it!=-1L})
   val session=q.running()!!
   db.close()
   val reopened=open()
   try{Assert.assertEquals(session,reopened.queries().running())}finally{reopened.close()}
  }finally{db.close();app.deleteDatabase(name)}
 }

 @Before fun onboard(){
  if(!app.prefs.getBoolean("ready",false)){
   button("Set up my nights")
   button("Set wake times")
   button("Choose tracking")
   button("Continue to privacy")
   button("Save and continue")
  }
 }
 private fun button(label:String){
  ui.waitUntil(10000){ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()}
  ui.onNodeWithText(label).performScrollTo().performClick()
 }
 @Test fun migrationPreservesDream()=runBlocking {
  val name="migration-${uid()}.db"
  val source=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().context.assets
   .open("dev.noctra.Store/1.json").bufferedReader().use{it.readText()}
  val entities=org.json.JSONObject(source).getJSONObject("database").getJSONArray("entities")
  val sqlite=app.openOrCreateDatabase(name,0,null)
  try{
   for(i in 0 until entities.length()){
    val entity=entities.getJSONObject(i)
    val table=entity.getString("tableName")
    fun create(record:org.json.JSONObject){
     sqlite.execSQL(record.getString("createSql").replace("\${TABLE_NAME}",table))
    }
    create(entity)
    val indices=entity.optJSONArray("indices")?:org.json.JSONArray()
    for(j in 0 until indices.length())create(indices.getJSONObject(j))
   }
   sqlite.execSQL("INSERT INTO Entry (id,title,body,mood,tags,at) VALUES ('a','Dream','Ocean',4,'water',123)")
   sqlite.version=1
  }finally{sqlite.close()}
  val upgraded=Room.databaseBuilder(app,Store::class.java,name).addMigrations(MIGRATION_1_2).build()
  try{
   val dream=upgraded.queries().journal().first().single()
   Assert.assertEquals("Ocean",dream.body)
   Assert.assertEquals(0,dream.vividness)
   Assert.assertEquals("",dream.notes)
  }finally{upgraded.close();app.deleteDatabase(name)}
 }
 @Test fun appearanceSchedule(){
  ui.onNodeWithContentDescription("Settings").performClick()
  button("Appearance")
  ui.onNodeWithText("Restore appearance schedule").performScrollTo().assertIsDisplayed()
  ui.onNodeWithContentDescription("Back").performScrollTo().performClick()
  ui.onNodeWithContentDescription("Back").performScrollTo().performClick()
  ui.onNodeWithText("Nap").assertExists()
 }
 @Test fun detectionOptions(){
  Assume.assumeTrue(app.prefs.getBoolean("ready",false))
  ui.onNodeWithContentDescription("Settings").performClick()
  button("Sleep tracking")
  button("Detection rules")
  ui.onNodeWithText("Learn from confirmed nights").performScrollTo().assertIsDisplayed()
  ui.onNodeWithText("Suggest afternoon naps").performScrollTo().assertIsDisplayed()
 }
 @Test fun relaxControls(){
  Assume.assumeTrue(app.prefs.getBoolean("ready",false))
  ui.onNodeWithText("Relax").performClick()
  button("Saved mixes")
  val name="instrument-"+uid().take(6)
  ui.onNodeWithText("Mix name").performScrollTo().performTextInput(name)
  button("Save mix")
  ui.waitUntil(5000){app.prefs.contains("mix/$name")}
  ui.onNodeWithText("Load · $name").assertExists()
  button("Delete selected mix")
  button("Confirm deletion")
  ui.waitUntil(5000){!app.prefs.contains("mix/$name")}
  ui.onNodeWithText("Load · $name").assertDoesNotExist()
  button("Breathing")
  button("Begin breathing")
  button("Stop now")
  ui.onNodeWithText("Begin breathing").assertExists()
 }
 @Test fun localBackupOnly(){
  Assert.assertEquals(android.content.pm.PackageManager.PERMISSION_DENIED,app.checkSelfPermission(android.Manifest.permission.INTERNET))
  Assert.assertTrue(LocalCreate().createIntent(app,"test.noctra").getBooleanExtra(android.content.Intent.EXTRA_LOCAL_ONLY,false))
  Assert.assertTrue(LocalOpen().createIntent(app,arrayOf("*/*")).getBooleanExtra(android.content.Intent.EXTRA_LOCAL_ONLY,false))
  ui.onNodeWithContentDescription("Settings").performClick()
  button("Backup and export")
  ui.onNodeWithText("Encrypted local file").performScrollTo().assertIsDisplayed()
  button("Restore")
  ui.onNodeWithText("Restore from a file").assertIsDisplayed()
  button("Export")
  ui.onNodeWithText("Export JSON").assertExists()
 }
 @Test fun localRoundTrip(){
  val source=Archive(2,listOf(Night(start=100,finish=200,slot=null)),listOf(Entry("dream","Dream","Sea",3,"test")),emptyList())
  val secret=uid()
  val file=java.io.File.createTempFile("local",".noctra",app.cacheDir)
  try{
   file.writeBytes(Vault.pack(com.google.gson.Gson().toJson(source).toByteArray(),secret))
   Assert.assertEquals(source,decodeArchive(Vault.unpack(file.readBytes(),secret)))
  }finally{file.delete()}
 }
 @Test fun privacyControls(){
  Assume.assumeTrue(app.prefs.getBoolean("ready",false))
  ui.onNodeWithContentDescription("Settings").performClick()
  button("Privacy and security")
  ui.onNodeWithText("Protect app and journal").performScrollTo().assertIsDisplayed()
  button("Erase all local Noctra data")
  ui.onNodeWithText("Cancel").performClick()
  ui.onNodeWithText("Erase everything locally").assertDoesNotExist()
 }
 @Test fun calendarNavigation(){
  Assume.assumeTrue(app.prefs.getBoolean("ready",false))
  ui.onNodeWithText("Insights").performClick()
  button("Calendar")
  button("Duration · hours")
  ui.onNodeWithText("Goal achieved · %").performClick()
  ui.onNodeWithText("Goal achieved · %").assertExists()
  ui.onNodeWithText("Journal").performClick()
  ui.onNodeWithText("Dream journal").assertExists()
  ui.onNodeWithText("Relax").performClick()
  ui.onNodeWithText("Play mix").assertExists()
 }
 @Test fun sessionLifecycle(){
  Assume.assumeTrue(app.packageName.endsWith(".sandbox"))
  Assert.assertTrue(runBlocking{app.q.nights().first().isEmpty()})
  button("Start sleep")
  ui.waitUntil(10000){ui.onAllNodesWithText("Temporarily awake").fetchSemanticsNodes().isNotEmpty()}
  ui.mainClock.advanceTimeBy(2200)
  capture("active")
  button("Temporarily awake")
  button("Resume sleep")
  ui.activityRule.scenario.recreate()
  button("I'm awake")
  ui.waitUntil(10000){ui.onAllNodesWithText("Morning report").fetchSemanticsNodes().isNotEmpty()}
  runBlocking{
   Assert.assertNull(app.q.running())
   Assert.assertTrue(app.q.nights().first().single().finish!=null)
  }
 }
}
