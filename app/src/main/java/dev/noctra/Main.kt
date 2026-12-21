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
fun duration(ms:Long)=if(ms in 1 until MIN)"<1 min" else "${ms/MIN/60}h ${ms/MIN%60}m"
val peach=Color(0xffffd4b9)
val lilac=Color(0xffc6bcff)
@Composable fun Main.SpaceSky(top:Color,base:Color,light:Boolean,animate:Boolean,landscape:Boolean){
 val life=androidx.lifecycle.compose.LocalLifecycleOwner.current
 var phase by remember{mutableFloatStateOf(0f)}
 LaunchedEffect(life,animate){
  if(animate)life.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED){
   while(true){
    phase=(android.os.SystemClock.elapsedRealtime()%48000L)/48000f
    delay(125)
   }
  }
 }
 Canvas(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top,base,base)))){
  val r=Random(55)
  val w=size.width
  val horizon=290.dp.toPx()
  val m=Offset(w*.83f,if(landscape)153.dp.toPx() else 0f)
  if(!landscape)return@Canvas
  val radius=26.dp.toPx()
  drawCircle(Brush.radialGradient(listOf(peach.copy(.45f),Color.Transparent),m,radius*4),radius*4,m)
  val t=if(animate)phase else 0f
  repeat(105){i->
   val alpha=(.48f+.35f*kotlin.math.sin(t*25f+i))*r.nextFloat()
   val at=Offset(w*r.nextFloat(),horizon*r.nextFloat())
   val width=r.nextFloat()*1.35.dp.toPx()
   if((at-m).getDistance()>radius*1.3f){
    drawCircle(Color.White.copy(alpha),width,at)
    if(i%13==0){
     drawLine(Color.White.copy(alpha),at-Offset(0f,width*3),at+Offset(0f,width*3),1.4f)
     drawLine(Color.White.copy(alpha),at-Offset(width*3,0f),at+Offset(width*3,0f),1.4f)
    }
   }
  }
  if(animate&&!light&&t>.94f){
   val p=(t-.94f)/.06f
   val head=Offset(w*(.87f-.45f*p),horizon*(.08f+.36f*p))
   val tail=head+Offset(48.dp.toPx(),-18.dp.toPx())
   drawLine(Brush.linearGradient(listOf(Color.White.copy(kotlin.math.sin(p*3.14159f).coerceIn(0f,1f)),Color.Transparent),head,tail),head,tail,1.dp.toPx())
  }
  val disk=Path().apply{addOval(Rect(m,radius))}
  val cover=Path().apply{addOval(Rect(m+Offset(radius*.36f,-radius*.28f),radius*.89f))}
  drawPath(if(light)disk else Path.combine(PathOperation.Difference,disk,cover),if(light)Color.White else peach)
  if(light){
   val haze=Brush.radialGradient(listOf(peach.copy(.72f),Color.Transparent),m+Offset(0f,radius),radius*4)
   drawCircle(haze,radius*4,m+Offset(0f,radius))
   drawCircle(Color(0xfffff4dc),radius,m)
  }
  repeat(4){layer->
   val y=horizon*(.67f+layer*.085f)
   val ridge=Path().apply{
    moveTo(0f,y)
    for(point in 0..130){
     val x=point/130f
     val height=kotlin.math.sin(8*x+layer)*.04f+kotlin.math.cos(17*x+layer*2)*.018f+kotlin.math.sin(32*x+layer)*.009f+.10f-.22f*x*x
     lineTo(w*x,y+horizon*height)
    }
    lineTo(w,size.height)
    lineTo(0f,size.height)
    close()
   }
   drawPath(ridge,Brush.verticalGradient(listOf(lerp(if(light)Color(0xffa8ade5) else Color(0xff6868ad),base,.20f+layer*.16f),base),y-horizon*.12f,horizon*1.12f))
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
  val done=remember(nights){nights.filter{it.finish!=null}.sortedByDescending{it.end()}}
  var page by rememberSaveable{mutableStateOf(if(prefs.getBoolean("ready",false))"Home" else "Welcome")}
  var selected by rememberSaveable{mutableStateOf("")}
  var theme by remember{mutableStateOf(prefs.getInt("theme",0))}
  var goal by remember{mutableIntStateOf(prefs.getInt("goal",480))}
  var time by remember{mutableLongStateOf(now())}
  val life=androidx.lifecycle.compose.LocalLifecycleOwner.current
  LaunchedEffect(life,page){life.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED){while(true){time=now();delay(if(page=="Sleep"||page=="Home")1000 else 30000)}}}
  val hour=stamp(time,"H").toInt()
  var revision by remember{mutableIntStateOf(0)}
  val schedule=remember(revision){hours()}
  val motion=remember(revision,page){!prefs.getBoolean("reduce",false)&&!prefs.getBoolean("savePower",false)&&!getSystemService(android.os.PowerManager::class.java).isPowerSaveMode}
  val light=active==null&&(theme==2||theme==3&&!isSystemInDarkTheme()||theme==0&&hour in schedule[1] until schedule[2])
  SideEffect{
   androidx.core.view.WindowCompat.getInsetsController(window,window.decorView).apply{
    isAppearanceLightStatusBars=light
    isAppearanceLightNavigationBars=light
   }
  }
  val top by animateColorAsState(when{
   light->Color(0xffd7e7ff)
   active!=null||theme!=0->Color(0xff222854)
   hour in schedule[0] until schedule[1]||page=="Report"->Color(0xff945b74)
   hour in schedule[2] until schedule[3]->Color(0xff483265)
   else->Color(0xff202851)
  },animationSpec=androidx.compose.animation.core.tween(if(motion)1600 else 0),label="sky")
  val base=if(light)Color(0xfff0f4fc)else Color(0xff0e1528)
  val scope=rememberCoroutineScope()
  val snack=remember{SnackbarHostState()}
  fun runTask(f:suspend ()->Unit){scope.launch{try{f()}catch(e:Exception){snack.showSnackbar(e.message?:"Unable to complete action")}}}
  fun track(key:String){runTask{app.track(key);if(key=="end"){selected=active?.id.orEmpty();page="Report"}else page="Sleep"}}
  var parent by rememberSaveable{mutableStateOf("Home")}
  var origin by rememberSaveable{mutableStateOf("Home")}
  var fromReport by rememberSaveable{mutableStateOf(false)}
  fun go(next:String){
   if(next=="Journal")fromReport=page=="Report"
   if(next==page)return
   if(next=="Settings")origin=page
   if(next in settingPages&&page !in settingPages)parent=page
   if(next=="Report")parent=page
   page=next
  }
  fun back(){
   page=when(page){
    in setupPages->setupPages[(setupPages.indexOf(page)-1).coerceAtLeast(0)]
    "Access","Detection"->"Tracking settings"
    "Settings"->origin
    in settingPages,"Report"->parent
    else->"Home"
   }
  }
  fun open(id:String){selected=id;go("Report")}
  fun setTheme(index:Int){theme=index;prefs.edit().putInt("theme",index).apply()}
  BackHandler(page!="Home"&&page!="Welcome"){back()}
  val colors=if(light)lightColorScheme(primary=Color(0xff5246ba),background=base,onBackground=darkInk,surface=Color.White,onSurface=darkInk)
   else darkColorScheme(primary=lilac,background=base,onBackground=Color(0xfff6f7ff),surface=Color(0xff192039),onSurface=Color.White,onPrimary=Color(0xff22184e))
  MaterialTheme(colorScheme=colors){
   CompositionLocalProvider(LocalContentColor provides colors.onBackground){
    Box(Modifier.fillMaxSize().background(base)){
     val landscape=page in listOf("Home","Welcome","Sleep")
     SpaceSky(if(landscape)top else lerp(top,base,.75f),base,light,motion&&landscape,landscape)
     Column(Modifier.safeDrawingPadding().fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally){
      key(page){
       Column(Modifier.weight(1f).widthIn(max=620.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=20.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
        Header(page,::back){go("Settings")}
        when(page){
         "Welcome"->{Spacer(Modifier.height(135.dp));Big("Understand your nights.");Text("Keep a private sleep diary offline. Phone activity can help estimate quiet periods. It cannot measure sleep stages.")
          Go("Set up my nights"){page="Goals"}}
         "Routine"->{
          Text("2 of 4")
          Big("Your weekly routine")
          Text("Set a wake time for each schedule. Noctra works backward from your sleep goal to suggest bedtime.")
          Schedule()
          Go("Choose tracking"){page="Tracking"}
         }
         "Tracking"->{
          Text("3 of 4")
          Big("How to track")
          TrackingChoice()
          Go("Continue to privacy"){page="Storage"}
         }
         "Storage"->{
          Text("4 of 4")
          StorageChoice{prefs.edit().putBoolean("ready",true).apply();page="Home"}
         }
         "Goals"->{
          Small("1 of 4")
          Big("Your sleep goal")
          Profile(goal){goal=it}
          CardBox{
           Title("Appearance")
           Segments(listOf("Auto","Dark","Light","System"),theme,::setTheme)
           Small("Auto follows the time of day. During sleep sessions, the screen always switches to dark.")
          }
          Go("Set wake times"){page="Routine"}
         }
         "Settings"->SettingsIndex(goal,theme,::go)
         in settingPages->SettingsDetail(page,goal,theme,{goal=it},::setTheme,{revision++},::go)
         "Home","Sleep"->Hub(page,time,goal,done,active,{key->
          if(key=="end")parent="Home"
          track(key)
         },::go,::open)
         "Insights"->Insights(done,goal,::open)
         "Report"->done.find{it.id==selected}?.let{n->Report(n,goal){go(it)}}?:Small("No completed session selected.")
         "Journal"->Journal(selected.ifEmpty{done.firstOrNull()?.id.orEmpty()},fromReport)
         "Relax"->Relax()
        }
        Spacer(Modifier.height(10.dp))
       }
      }
      if(page in tabs)Dock(page){if(it!=page){selected="";go(it)}}
     }
     SnackbarHost(snack,Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
   }
  }
 }
}
