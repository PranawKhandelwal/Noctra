package dev.noctra

import android.app.*
import android.content.*
import android.media.*
import android.os.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlin.math.*
import kotlin.random.Random

val voices=listOf("Gentle rain","Ocean waves","Fireplace","Brown noise","White noise")
class Sounds:Service(){
 companion object { @Volatile var playing=false }
 override fun onBind(i:Intent?)=null
 private var player:Job?=null
 private val manager by lazy{getSystemService(AudioManager::class.java)}
 private val attributes=AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
 @Volatile private var audible=true
 private val focus=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attributes)
  .setOnAudioFocusChangeListener{audible=it>0;if(it==AudioManager.AUDIOFOCUS_LOSS)stopSelf()}.build()
 override fun onStartCommand(intent:Intent?,flags:Int,id:Int):Int{
  if(intent?.action=="stop"){stopSelf();return START_NOT_STICKY}
  val stop=PendingIntent.getService(this,0,Intent(this,Sounds::class.java).setAction("stop"),PendingIntent.FLAG_IMMUTABLE)
  startForeground(7,notice("Noctra · Soundscape").addAction(Notification.Action.Builder(null,"Stop",stop).build()).build())
  if(manager.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){stopSelf();return START_NOT_STICKY}
  if(player==null)player=CoroutineScope(Dispatchers.IO).launch{
   val track=AudioTrack.Builder().setAudioAttributes(attributes).setAudioFormat(AudioFormat.Builder().setSampleRate(24000)
    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()).setBufferSizeInBytes(9600).build()
   val block=ShortArray(1200)
   val end=SystemClock.elapsedRealtime()+prefs.getInt("timer",30)*MIN
   var low=0.0;var last=0.0;var pop=0.0;var t=0.0
   try{
    track.play()
    playing=true
    while(isActive){
     val left=end-SystemClock.elapsedRealtime()
     if(left<=0)break
     val v=DoubleArray(5){prefs.getFloat("v$it",if(it==0).4f else 0f).toDouble()}
     val gain=if(audible)min(1.0,left/20000.0) else 0.0
     for(i in block.indices){
      val white=Random.nextDouble(-1.0,1.0)
      low=low*.985+white*.015
      pop=if(Random.nextDouble()<.001)white else pop*.92
      val mix=(white-last)*.24*v[0]+low*(2+2*sin(t))*v[1]+(pop+low)*v[2]+low*4*v[3]+white*.5*v[4]
      last=white;t+=.000035
      block[i]=(mix.coerceIn(-1.0,1.0)*gain*14000).toInt().toShort()
     }
     if(track.write(block,0,block.size)<0)break
    }
   }finally{playing=false;track.release();stopSelf()}
  }
  return START_NOT_STICKY
 }
 override fun onDestroy(){player?.cancel();manager.abandonAudioFocusRequest(focus);super.onDestroy()}
}
@Composable fun Main.Relax(){
 Big("Drift away")
 CardBox{
  voices.forEachIndexed{i,s->
   var v by remember{mutableFloatStateOf(prefs.getFloat("v$i",if(i==0).4f else 0f))}
   Text(s)
   Slider(v,{v=it;prefs.edit().putFloat("v$i",it).apply()})
  }
  var timer by remember{mutableIntStateOf(prefs.getInt("timer",30))}
  Step("Timer · $timer min",timer,5..180,5){timer=it;prefs.edit().putInt("timer",it).apply()}
  Go("Play mix"){startForegroundService(Intent(this@Relax,Sounds::class.java))}
  Go("Stop sounds"){stopService(Intent(this@Relax,Sounds::class.java))}
 }
 CardBox{
  Big("Breathe")
  var pattern by remember{mutableIntStateOf(0)}
  var running by remember{mutableStateOf(false)}
  var elapsed by remember{mutableIntStateOf(0)}
  val steps=listOf(listOf(4,0,6,0),listOf(4,4,4,4),listOf(4,7,8,0))[pattern]
  LaunchedEffect(running,pattern){elapsed=0;while(running&&elapsed<120){delay(1000);elapsed++};running=false}
  val phase=steps.runningFold(0,Int::plus).drop(1).indexOfFirst{it>elapsed%steps.sum()}
  if(running){
   val size by androidx.compose.animation.core.animateDpAsState(if(phase<2)150.dp else 75.dp,androidx.compose.animation.core.tween(steps[phase]*1000),label="breath")
   Box(Modifier.fillMaxWidth().height(160.dp),contentAlignment=Alignment.Center){Box(Modifier.size(size).background(lilac.copy(.45f),CircleShape));Text(listOf("Inhale","Hold","Exhale","Hold")[phase])}
  }else Go(listOf("Gentle · 4–6","Box · 4–4–4–4","4–7–8")[pattern]){pattern=(pattern+1)%3}
  Go(if(running)"Stop" else "Begin two minutes"){running=!running}
 }
}

