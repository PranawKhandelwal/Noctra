package dev.noctra

import android.os.PowerManager
import android.view.WindowManager
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.*
import kotlinx.coroutines.*

val periods=listOf("Dawn","Daylight","Twilight","Midnight")
val defaults=listOf(5,9,17,21)
fun Main.hours()=periods.mapIndexed{i,key->prefs.getInt(key,defaults[i])}
@Composable fun Main.Appearance(change:()->Unit){
 CardBox{
  Title("Theme timing")
  val values=hours()
  periods.forEachIndexed{i,k->
   val hour=values[i]
   val low=if(i==0)0 else values[i-1]+1
   val high=if(i==3)23 else values[i+1]-1
   Step("$k · ${clock(hour*60)}",hour,low..high){
    prefs.edit().putInt(k,it).apply()
    change()
   }
  }
  Option("reduce","Reduce motion"){change()}
  Option("savePower","Static sky to save power"){change()}
  Option("dim","Dim active session after 30 s")
  Option("bedside","Move bedside clock each minute")
  Text("Your normal screen timeout is unchanged.")
  Go("Restore appearance schedule"){
   val edit=prefs.edit()
   periods.forEach{edit.remove(it)}
   edit.apply()
   change()
  }
 }
}
@Composable fun Main.Bedside(time:Long){
 if(prefs.getBoolean("bedside",false)){
  val minute=time/MIN
  Box(Modifier.fillMaxWidth().height(90.dp),contentAlignment=Alignment.Center){
   Text(stamp(time),fontSize=44.sp,modifier=Modifier.offset(((minute%7)-3).toInt().dp*5,((minute%5)-2).toInt().dp*4))
  }
 }
 val life=LocalLifecycleOwner.current
 if(prefs.getBoolean("dim",false)){
  LaunchedEffect(life){
   life.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED){
    val old=window.attributes.screenBrightness
    try{
     delay(30000)
     window.attributes=window.attributes.apply{screenBrightness=.04f}
     awaitCancellation()
    }finally{
     window.attributes=window.attributes.apply{screenBrightness=old}
    }
   }
  }
 }
}
