package dev.noctra

import android.content.*
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.material3.*

@Composable fun Dictate(append:(String)->Unit){
 var confirm by remember{mutableStateOf(false)}
 var error by remember{mutableStateOf(false)}
 val launcher=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){r->
  if(r.resultCode==android.app.Activity.RESULT_OK)
   r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(append)
 }
 TextButton({confirm=true}){Text("Dictate dream")}
 if(error)Text("No speech recognition service available.")
 if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Use Android speech recognition?")},
  text={Text("Your device’s speech provider may process audio online. Noctra requests offline recognition and receives the transcript.")},
  dismissButton={TextButton({confirm=false}){Text("Cancel")}},
  confirmButton={TextButton({
   confirm=false
   try{
    launcher.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
     .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
     .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true))
   }catch(e:ActivityNotFoundException){error=true}
  }){Text("Continue")}})
}
