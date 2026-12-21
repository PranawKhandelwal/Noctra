package dev.noctra

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*

class DeviceTest {
 @get:Rule val ui=createAndroidComposeRule<Main>()
 private val app get()=ApplicationProvider.getApplicationContext<Noctra>()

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
  val name="instrument-"+uid().take(6)
  ui.onNodeWithText("Mix name").performScrollTo().performTextInput(name)
  button("Save mix")
  ui.waitUntil(5000){app.prefs.contains("mix/$name")}
  ui.onNodeWithText("Load · $name").assertExists()
  button("Delete selected mix")
  button("Confirm deletion")
  ui.waitUntil(5000){!app.prefs.contains("mix/$name")}
  ui.onNodeWithText("Load · $name").assertDoesNotExist()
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
  ui.onNodeWithText("Local files").performScrollTo().assertIsDisplayed()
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
  button("Duration · hours")
  ui.onNodeWithText("Goal achieved · %").assertExists()
  ui.onNodeWithText("Journal").performClick()
  ui.onNodeWithText("Dream journal").assertExists()
  ui.onNodeWithText("Relax").performClick()
  ui.onNodeWithText("Drift away").assertExists()
 }
 @Test fun sessionLifecycle(){
  Assume.assumeTrue(app.packageName.endsWith(".sandbox"))
  Assert.assertTrue(runBlocking{app.q.nights().first().isEmpty()})
  button("Start sleep")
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
