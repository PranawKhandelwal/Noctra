package dev.noctra

import android.app.NotificationManager
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

val setupPages=listOf("Welcome","Goals","Routine","Tracking","Storage")
@Composable fun Main.TrackingChoice(){
 var mode by rememberSaveable{mutableIntStateOf(prefs.getInt("mode",if(prefs.getBoolean("auto",false))2 else 0))}
 var usage by remember{mutableStateOf(canReviewUsage())}
 var notify by remember{mutableStateOf(false)}
 LifecycleEventEffect(Lifecycle.Event.ON_RESUME){
  usage=canReviewUsage()
  notify=getSystemService(NotificationManager::class.java).areNotificationsEnabled()
 }
 listOf("Manual · start each night","Automatic · review quiet windows","Hybrid · track and review").forEachIndexed{i,name->
  Row(verticalAlignment=Alignment.CenterVertically){
   RadioButton(mode==i,{
    mode=i
    prefs.edit().putInt("mode",i).putBoolean("auto",i>0).apply()
   })
   Text(name)
  }
 }
 if(mode!=0){
  Text("Usage access lets Noctra review up to 36 hours of screen and app history. Estimated quiet periods may include time awake.")
  if(!usage)Go("Open usage access"){startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))}
  else Text("Usage access enabled")
  if(!usage)Text("You can continue manually until access is enabled.")
 }
 Text("Optional notifications show a running timer, quick controls and reminders.")
 if(!notify)TextButton({
  if(android.os.Build.VERSION.SDK_INT>=33)requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"),1)
  else startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,packageName))
 }){Text("Allow tracking controls")}
 else Text("Notifications enabled")
}
@Composable fun Main.StorageChoice(done:()->Unit){
 Big("Keep your diary private")
 Text("Sessions and dreams stay on this phone by default. You can export files or connect Google later in Settings.")
 Go("Save and continue",done)
 var show by rememberSaveable{mutableStateOf(false)}
 TextButton({show=!show}){Text(if(show)"Close backup settings" else "Optional backup and restore")}
 if(show)Backup()
}
