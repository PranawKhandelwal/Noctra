package dev.noctra

import android.app.*
import android.content.*
import android.media.*
import android.os.*
import android.media.session.MediaSession
import android.media.session.PlaybackState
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
 companion object { @Volatile var playing=false; @Volatile var until=0L }
 override fun onBind(i:Intent?)=null
 private var player:Job?=null
 private val manager by lazy{getSystemService(AudioManager::class.java)}
 private val attributes=AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
 @Volatile private var audible=true
 private lateinit var session:MediaSession
 @Volatile private var paused=false
 override fun onCreate(){
  super.onCreate()
  session=MediaSession(this,"Noctra")
  session.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,"Sleep soundscape").putString(MediaMetadata.METADATA_KEY_ARTIST,"Noctra").build())
  session.setCallback(object:MediaSession.Callback(){
   override fun onPlay(){if(manager.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED){paused=false;audible=true;state()}}
   override fun onPause(){paused=true;manager.abandonAudioFocusRequest(focus);state()}
   override fun onStop(){stopSelf()}
  })
 }
 private fun state(){
  val current=if(paused||!audible)PlaybackState.STATE_PAUSED else PlaybackState.STATE_PLAYING
  session.setPlaybackState(PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_STOP)
   .setState(current,PlaybackState.PLAYBACK_POSITION_UNKNOWN,if(current==PlaybackState.STATE_PLAYING)1f else 0f).build())
 }
 private val focus=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attributes)
  .setOnAudioFocusChangeListener{audible=it>0;state();if(it==AudioManager.AUDIOFOCUS_LOSS)stopSelf()}.build()
 override fun onStartCommand(intent:Intent?,flags:Int,id:Int):Int{
  if(intent?.action=="stop"){stopSelf();return START_NOT_STICKY}
  val stop=PendingIntent.getService(this,0,Intent(this,Sounds::class.java).setAction("stop"),PendingIntent.FLAG_IMMUTABLE)
  startForeground(7,notice("Noctra · Soundscape").setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0)).addAction(Notification.Action.Builder(null,"Stop",stop).build()).build())
  if(manager.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){stopSelf();return START_NOT_STICKY}
  paused=false;audible=true;session.isActive=true;state()
  if(player==null)player=CoroutineScope(Dispatchers.IO).launch{
   val track=AudioTrack.Builder().setAudioAttributes(attributes).setAudioFormat(AudioFormat.Builder().setSampleRate(24000)
    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()).setBufferSizeInBytes(9600).build()
   val block=ShortArray(1200)
   val end=SystemClock.elapsedRealtime()+prefs.getInt("timer",30)*MIN
   until=end
   var low=0.0;var last=0.0;var pop=0.0;var t=0.0
   try{
    track.play()
    playing=true
    while(isActive){
     val left=end-SystemClock.elapsedRealtime()
     if(left<=0)break
     if(paused||!audible){delay(200);continue}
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
 override fun onDestroy(){session.release();player?.cancel();manager.abandonAudioFocusRequest(focus);super.onDestroy()}
}
@Composable fun Main.Relax(){
 Big("Relax")
 var view by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(0)}
 Segments(listOf("Sounds","Breathing"),view){view=it}
 if(view==1){Breathing();return}
 var active by remember{mutableStateOf(Sounds.playing)}
 var remaining by remember{mutableLongStateOf(0L)}
 LaunchedEffect(Unit){
  while(true){active=Sounds.playing;remaining=(Sounds.until-SystemClock.elapsedRealtime()).coerceAtLeast(0);delay(1000)}
 }
 CardBox{
  var timer by remember{mutableIntStateOf(prefs.getInt("timer",30))}
  if(active)Title("Playing · ${duration(remaining)} left")
  else Step("Sleep timer · $timer min",timer,5..180,5){timer=it;prefs.edit().putInt("timer",it).apply()}
  val intent=remember{Intent(this@Relax,Sounds::class.java)}
  Go(if(active)"Stop sounds" else "Play mix"){if(active)stopService(intent) else startForegroundService(intent)}
 }
 CardBox{
  Title("Your soundscape")
  Small("Blend sounds with the sliders. Tap a sound icon to mute it.")
  Mixer()
 }
}
