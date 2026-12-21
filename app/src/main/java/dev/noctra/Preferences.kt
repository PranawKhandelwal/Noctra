package dev.noctra

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.*
import kotlinx.coroutines.*
import android.app.NotificationManager
import android.content.*
import android.provider.Settings

val settingPages=listOf("Profile","Schedule","Reminders","Tracking settings","Detection","Access","Appearance","Privacy","Backup","Health Connect")
val looks=listOf("Dynamic","Midnight","Daylight","System")
@Composable fun Main.SettingsIndex(goal:Int,theme:Int,go:(String)->Unit){
 Big("Settings")
 CardBox{
  LinkRow("person","Profile and goal","${prefs.getString("name","").orEmpty().ifBlank{"Sleep goal"}} · ${duration(goal*MIN)}"){go("Profile")}
  LinkRow("calendar","Sleep schedule","Weekdays and weekends",skyBlue){go("Schedule")}
  LinkRow("bell","Reminders","Wind down, bedtime and naps",peach){go("Reminders")}
 }
 CardBox{
  LinkRow("pulse","Sleep tracking",if(prefs.getBoolean("auto",false))"Automatic review on" else "Manual tracking",mint){go("Tracking settings")}
  LinkRow("moon","Appearance",looks[theme]){go("Appearance")}
 }
 CardBox{
  LinkRow("privacy","Privacy and security","App lock and local data",mint){go("Privacy")}
  LinkRow("files","Backup and export","Save or restore a local file",skyBlue){go("Backup")}
  LinkRow("pulse","Health Connect","Import sleep records",peach){go("Health Connect")}
 }
 Small("Noctra  ·  Understand your nights.")
}
@Composable fun Main.Profile(goal:Int,update:(Int)->Unit){
 var name by remember{mutableStateOf(prefs.getString("name","").orEmpty())}
 CardBox{
  OutlinedTextField(name,{name=it.take(36);prefs.edit().putString("name",name).apply()},Modifier.fillMaxWidth(),singleLine=true,label={Text("Nickname (optional)")})
  Step("Sleep goal · ${duration(goal*MIN)}",goal,180..720,15){update(it);prefs.edit().putInt("goal",it).apply();planReminders()}
  Small("Your goal sets the bedtime suggestion and progress ring.")
 }
}
@Composable fun Main.SettingsDetail(page:String,goal:Int,theme:Int,setGoal:(Int)->Unit,setTheme:(Int)->Unit,refresh:()->Unit,go:(String)->Unit){
 Big(when(page){"Profile"->"Profile and goal";"Tracking settings"->"Sleep tracking";"Access"->"Tracking access";"Backup"->"Backup and export";"Detection"->"Detection rules";else->page})
 when(page){
  "Profile"->Profile(goal,setGoal)
  "Schedule"->{Schedule();Plan(goal,now())}
  "Reminders"->Reminders()
  "Tracking settings"->{
   CardBox{Title("Tracking mode");TrackingChoice()}
   CardBox{
    LinkRow("privacy","Permissions","Activity and notifications",mint){go("Access")}
    LinkRow("tune","Detection rules","Advanced timing and sensitivity",skyBlue){go("Detection")}
   }
  }
  "Access"->Access()
  "Detection"->Detection()
  "Appearance"->{
   CardBox{
    Title("Theme")
    looks.forEachIndexed{i,name->Row(Modifier.fillMaxWidth().clip(panel).selectable(theme==i,role=Role.RadioButton){setTheme(i)}.heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){
     RadioButton(theme==i,null);Spacer(Modifier.width(12.dp));Text(name)
    }}
   }
   Appearance(refresh)
  }
  "Backup"->Backup()
  "Privacy"->Privacy()
  "Health Connect"->CardBox{
   Small("Import sleep windows from Health Connect. Choose a confirmed session in your history to send it back.")
   Health()
  }
 }
}
@Composable fun Main.Access(){
 val nm=getSystemService(NotificationManager::class.java)
 var access by remember{mutableStateOf(canReviewUsage())}
 var listener by remember{mutableStateOf(false)}
 androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME){
  access=canReviewUsage()
  listener=nm.isNotificationListenerAccessGranted(ComponentName(this@Access,Listener::class.java))
 }
 CardBox{
  Title("Phone activity")
  Small("Screen changes and app usage help estimate quiet periods over the last 36 hours.")
  LinkRow("pulse","Usage access",if(access)"Allowed" else "Off",mint){startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))}
  LinkRow("bell","Sleep controls",if(nm.areNotificationsEnabled())"Notifications allowed" else "Notifications off",peach){
   startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,packageName))
  }
 }
 CardBox{
  Title("Night Replay")
  Small("Show when notifications arrived and which app sent them. Message text is never saved.")
  LinkRow("bell","Notification access",if(listener)"Allowed" else "Off",skyBlue){startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}
  if(listener){
   var exclude by remember{mutableStateOf(prefs.getString("exclude","").orEmpty())}
   OutlinedTextField(exclude,{exclude=it;prefs.edit().putString("exclude",it.replace(" ","")).apply()},label={Text("Excluded packages")},supportingText={Text("Separate package names with commas.")})
  }
 }
 Fold("tune","Troubleshooting"){
  Text("After a force-stop, reopen Noctra. Battery restrictions on ${android.os.Build.MANUFACTURER} can delay collection.")
  prefs.getString("error",null)?.let{Text(it)}
 }
}
@Composable fun Main.Detection(){
 CardBox{
  Title("Signals")
  Option("v2","Version 2 · use recent patterns and unlocked apps",true)
  Option("learn","Learn from confirmed nights",true)
  Option("silent","Consider silent mode and DND",true)
  Option("charge","Consider charging",true)
  Option("autoNap","Suggest afternoon naps")
  Text("Nap review uses version 2 with automatic tracking, a recent interaction, a lock and a quiet ringer. Naps stay separate from nights.")
  var threshold by remember{mutableIntStateOf(prefs.getInt("threshold",70))}
  Step("Minimum evidence · $threshold",threshold,55..95,5){threshold=it;prefs.edit().putInt("threshold",it).apply()}
  var reset by remember{mutableStateOf(false)}
  TextButton({prefs.edit().putLong("learnSince",now()).apply();reset=true}){Text(if(reset)"Patterns reset" else "Reset learned patterns")}
 }
 CardBox{
  Title("Timing and retention")
  for((k,label,default) in listOf(Triple("idle","Quiet minutes",30),Triple("wake","Wake minutes",10),Triple("from","Start hour",22),Triple("until","End hour",8),Triple("days","Event retention days",30))){
   var v by remember{mutableIntStateOf(prefs.getInt(k,default))}
   Step("$label · $v",v,when(k){"days"->1..365;"idle","wake"->5..120;else->0..23},if(k=="idle"||k=="wake")5 else 1){v=it;prefs.edit().putInt(k,it).apply()}
  }
 }

}
