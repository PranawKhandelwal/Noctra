package dev.noctra

import android.content.Intent
import androidx.lifecycle.repeatOnLifecycle
import android.provider.Settings
import android.os.Bundle
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import java.time.*
import java.time.format.DateTimeFormatter
import kotlin.random.Random

fun stamp(t:Long,pattern:String="HH:mm")=Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(pattern))
fun duration(ms:Long)="${ms/MIN/60}h ${ms/MIN%60}m"
val peach=Color(0xffffd4b9)
val lilac=Color(0xffc6bcff)
val panel=RoundedCornerShape(25.dp)
@Composable fun CardBox(block:@Composable ColumnScope.()->Unit){
 Column(Modifier.fillMaxWidth().background(Color.White.copy(.075f),panel).border(1.dp,Color.White.copy(.13f),panel).padding(19.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=block)
}
@Composable fun Big(s:String)=Text(s,fontSize=29.sp,lineHeight=35.sp)
@Composable fun Go(s:String,action:()->Unit)=Button(action,Modifier.fillMaxWidth().heightIn(min=50.dp)){Text(s)}
@Composable fun SpaceSky(top:Color,base:Color,light:Boolean){
 Canvas(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top,base,base)))){
  val r=Random(55)
  repeat(110){drawCircle(Color.White.copy(r.nextFloat()*.7f),r.nextFloat()*3,Offset(size.width*r.nextFloat(),size.height*r.nextFloat()*.54f))}
  val m=Offset(size.width*.82f,88.dp.toPx())
  drawCircle(Brush.radialGradient(listOf(peach.copy(.35f),Color.Transparent),m,105.dp.toPx()),105.dp.toPx(),m)
  drawCircle(if(light)Color.White else peach,30.dp.toPx(),m)
  if(!light)drawCircle(top,27.dp.toPx(),m+Offset(10.dp.toPx(),-9.dp.toPx()))
  repeat(3){i->
   val h=size.height*(.34f+i*.04f)
   drawPath(Path().apply{moveTo(0f,h);cubicTo(size.width*.35f,h-280+i*100,size.width*.64f,h+230-i*180,size.width,h-90);lineTo(size.width,size.height);lineTo(0f,size.height);close()},base.copy(.36f))
  }
 }
}
class Main:ComponentActivity(){
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState);enableEdgeToEdge()
  if(prefs.getBoolean("protect",false))window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
  setContent{Gate()}
 }
 override fun onResume(){super.onResume();app.scope.launch{runCatching{app.reconcile();app.refresh()}.onFailure{prefs.edit().putString("error",it.message).apply()}}}
 @Composable fun Shell(){
  val nights by remember{app.q.nights()}.collectAsStateWithLifecycle(emptyList())
  val active=nights.find{it.finish==null}
  val done=nights.filter{it.finish!=null}
  var page by rememberSaveable{mutableStateOf(if(prefs.getBoolean("ready",false))"Home" else "Welcome")}
  var selected by rememberSaveable{mutableStateOf("")}
  var theme by remember{mutableStateOf(prefs.getInt("theme",0))}
  var goal by remember{mutableIntStateOf(prefs.getInt("goal",480))}
  var time by remember{mutableLongStateOf(now())}
  val life=androidx.lifecycle.compose.LocalLifecycleOwner.current
  LaunchedEffect(life){life.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED){while(true){time=now();delay(1000)}}}
  val hour=stamp(time,"H").toInt()
  val light=active==null&&(theme==2||theme==3&&!isSystemInDarkTheme()||theme==0&&hour in 9..16)
  val top by animateColorAsState(when{
   light->Color(0xffb5d6ff)
   active!=null||theme!=0->Color(0xff222854)
   hour in 5..8||page=="Report"->Color(0xff945b74)
   hour in 17..20->Color(0xff633d82)
   else->Color(0xff202851)
  },label="sky")
  val base=if(light)Color(0xffeef5ff)else Color(0xff090e24)
  val scope=rememberCoroutineScope()
  val snack=remember{SnackbarHostState()}
  fun runTask(f:suspend ()->Unit){scope.launch{try{f()}catch(e:Exception){snack.showSnackbar(e.message?:"Unable to complete action")}}}
  fun track(key:String){runTask{app.track(key);if(key=="end"){selected=active?.id.orEmpty();page="Report"}else page="Sleep"}}
  val tabs=listOf("Home","Insights","Sleep","Relax","Journal")
  BackHandler(page!="Home"&&page!="Welcome"){page="Home"}
  MaterialTheme(colorScheme=if(light)lightColorScheme(primary=Color(0xff42377f)) else darkColorScheme(primary=lilac,background=base)){
   CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground){
    Box(Modifier.fillMaxSize()){
     SpaceSky(top,base,light)
     Column(Modifier.safeDrawingPadding().fillMaxSize()){
      key(page){
      Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(15.dp)){
       Row(verticalAlignment=Alignment.CenterVertically){
        Text("N O C T R A",letterSpacing=2.sp,modifier=Modifier.weight(1f))
        if(page!="Welcome")TextButton({page=if(page=="Settings")"Home" else "Settings"}){Text(if(page=="Settings")"Done" else "Settings")}
       }
        when(page){
         "Welcome"->{Spacer(Modifier.height(135.dp));Big("Understand your nights.");Text("Keep a private sleep diary offline. Phone activity can help estimate quiet periods. It cannot measure sleep stages.")
          Go("Set up my nights"){page="Settings"}}
         "Settings"->{
          Big("Your rhythm")
          var name by remember{mutableStateOf(prefs.getString("name","").orEmpty())}
          OutlinedTextField(name,{name=it;prefs.edit().putString("name",it).apply()},label={Text("Nickname (optional)")})
          Step("Goal · ${duration(goal*MIN)}",goal,180..720,15){goal=it;prefs.edit().putInt("goal",it).apply();planReminders()}
          Go("Appearance · "+listOf("Dynamic","Midnight","Daylight","System")[theme]){theme=(theme+1)%4;prefs.edit().putInt("theme",theme).apply()}
          Schedule()
          Reminders()
          Options()
          Go("Save and continue"){prefs.edit().putBoolean("ready",true).apply();page="Home"}
         }
         "Home","Sleep"->{
          Text(stamp(time,"EEEE, d MMMM"))
          Big(if(active!=null)"Rest easy" else if(page=="Sleep")"A little time for you" else (if(hour<12)"Good morning" else if(hour<17)"Good afternoon" else "Good evening")+prefs.getString("name","")?.takeIf{it.isNotBlank()}?.let{", $it"}.orEmpty())
          val last=done.firstOrNull{it.source!="Nap"}
          val ms=if(active!=null)time-active.start else last?.let{it.end()-it.begin()}?:0L
          val progress by animateFloatAsState((ms.toFloat()/(goal*MIN)).coerceIn(0f,1f),label="goal")
          Box(Modifier.align(Alignment.CenterHorizontally).size(226.dp),contentAlignment=Alignment.Center){
           Canvas(Modifier.fillMaxSize().padding(10.dp)){
            drawCircle(lilac.copy(.22f),style=Stroke(9.dp.toPx()))
            drawArc(Brush.sweepGradient(listOf(lilac,peach,lilac)),-90f,360f*progress,false,style=Stroke(9.dp.toPx(),cap=StrokeCap.Round))
           }
           Column(horizontalAlignment=Alignment.CenterHorizontally){
            Text(if(active!=null)"Elapsed" else "Last night logged")
            Big(if(active==null&&last==null)"—" else duration(ms))
            Text("Goal  "+duration(goal*MIN))
           }
          }
          if(active==null){
           Go("I'm going to sleep"){track("Manual")}
           OutlinedButton({track("Nap")},Modifier.fillMaxWidth()){Text("Start a nap")}
           Text(if(prefs.getBoolean("auto",false))"Automatic review enabled" else "Manual tracking")
           Plan(goal,time)
           done.take(7).forEach{n->History(n){selected=n.id;page="Report"}}
          }else{
           val events by remember(active.id){app.q.events(active.start,Long.MAX_VALUE)}.collectAsStateWithLifecycle(emptyList())
           val paused=events.lastOrNull{it.kind=="pause"||it.kind=="resume"}?.kind=="pause"
           val target=active.start+(if(active.source=="Nap")prefs.getInt("nap",20) else goal)*MIN
           Text("Target · ${stamp(target)}")
           Text("Started ${stamp(active.start)}  ·  ${events.count{it.kind=="notification"}} notifications")
           active.wake?.let{Text("Possible wake time ${stamp(it)}")}
           Go(if(paused)"Resume sleep" else "Temporarily awake"){track(if(paused)"resume" else "pause")}
           Go("I'm awake"){track("end")}
          }
         }
         "Insights"->Insights(done,goal){selected=it;page="Report"}
         "Report"->done.find{it.id==selected}?.let{n->Report(n,goal){page=it}}?:Text("No completed session selected.")
         "Journal"->Journal(selected.ifEmpty{done.firstOrNull()?.id.orEmpty()})
         "Relax"->Relax()
        }
       }
      }
      if(page!="Welcome")Row(Modifier.padding(8.dp).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant,CircleShape).padding(4.dp)){
       tabs.forEach{tab->Box(Modifier.weight(1f).background(if(tab==page)MaterialTheme.colorScheme.primary else Color.Transparent,CircleShape).clickable{page=tab}.heightIn(min=50.dp),contentAlignment=Alignment.Center){Text(tab,fontSize=12.sp,color=if(tab==page)MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)}}
      }
     }
     SnackbarHost(snack,Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
   }
  }
 }
}



