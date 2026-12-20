package dev.noctra

import android.app.*
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

@Suppress("DEPRECATION")
fun Main.authenticate(onError:(String)->Unit,onSuccess:()->Unit):CancellationSignal{
 val signal=CancellationSignal()
 if(!getSystemService(KeyguardManager::class.java).isDeviceSecure){
  onError("Set a screen lock in Android settings first.")
  return signal
 }
 BiometricPrompt.Builder(this).setTitle("Unlock Noctra").setDeviceCredentialAllowed(true)
  .build().authenticate(signal,mainExecutor,object:BiometricPrompt.AuthenticationCallback(){
   override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult){
    if(!signal.isCanceled&&!isFinishing)onSuccess()
   }
   override fun onAuthenticationError(code:Int,message:CharSequence){
    if(!signal.isCanceled)onError(message.toString())
   }
  })
 return signal
}

@Composable fun Main.Gate(){
 var locked by remember{mutableStateOf(prefs.getBoolean("protect",false))}
 var error by remember{mutableStateOf("")}
 var prompt by remember{mutableStateOf<CancellationSignal?>(null)}
 LifecycleEventEffect(Lifecycle.Event.ON_STOP){
  prompt?.cancel()
  locked=prefs.getBoolean("protect",false)
 }
 var started by remember{mutableStateOf(!locked)}
 if(!locked)started=true
 if(started){
  androidx.compose.foundation.layout.Box(if(locked)Modifier.size(0.dp).clearAndSetSemantics{} else Modifier.fillMaxSize()){Shell()}
 }
 if(locked){
 androidx.activity.compose.BackHandler{moveTaskToBack(true)}
 Surface(color=Color(0xff101638),contentColor=Color.White,modifier=Modifier.fillMaxSize()){
  Column(Modifier.safeDrawingPadding().padding(32.dp),verticalArrangement=Arrangement.Center){
   Big("Your nights are private")
   Text(error)
   Go("Unlock Noctra"){
    prompt?.cancel()
    prompt=authenticate({error=it}){locked=false}
   }
  }
 }
}
}
@Composable fun Main.Privacy(){
 var protected by remember{mutableStateOf(prefs.getBoolean("protect",false))}
 var message by remember{mutableStateOf("")}
 var confirm by remember{mutableStateOf(false)}
 CardBox{
  Big("Privacy")
  Text("Sessions, activity and journal entries live in this app’s local storage. Google backups and exported files are separate copies.")
  Text("App lock protects screens and journal access with Android biometrics or device credentials. It blocks screenshots. Notification and widget controls remain available.")
  Go(if(protected)"Turn off app lock" else "Protect app and journal"){
   authenticate({message=it}){
    protected=!protected
    prefs.edit().putBoolean("protect",protected).apply()
    if(protected)window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    message=""
   }
  }
  Text(message)
  TextButton({confirm=true}){Text("Erase all local Noctra data")}
 }
 if(confirm)AlertDialog(onDismissRequest={confirm=false},
  title={Text("Permanently erase this installation?")},
  text={Text("Deletes sessions, active timers, activity, journals, settings and recovery snapshots. The app will close. Drive, Health Connect and exported files are untouched.")},
  dismissButton={TextButton({confirm=false}){Text("Cancel")}},
  confirmButton={TextButton({
   confirm=false
   if(!getSystemService(ActivityManager::class.java).clearApplicationUserData())message="Could not erase storage. Use Android app settings."
  }){Text("Erase everything locally")}})
}