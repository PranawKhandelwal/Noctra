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
import androidx.compose.ui.graphics.vector.PathParser

val darkInk=Color(0xff11182d)
val mint=Color(0xff80ddc8)
val skyBlue=Color(0xff8ecbff)
val tabs=listOf("Home","Insights","Sleep","Relax","Journal")
val panel=RoundedCornerShape(24.dp)
val darkUi:Boolean @Composable get()=MaterialTheme.colorScheme.background.luminance()<.4f
val secondary:Color @Composable get()=if(darkUi)Color(0xffb8c1db) else Color(0xff52617c)
val accent:Color @Composable get()=MaterialTheme.colorScheme.primary
val plate:Color @Composable get()=if(darkUi)Color(0xff1b2440) else Color.White

private val paths=mapOf(
 "Home" to "M3 10 L12 2.8 L21 10 V19 Q21 21 19 21 H15 V14 H9 V21 H5 Q3 21 3 19 Z",
 "Insights" to "M4 20 V13 M10 20 V9 M16 20 V12 M22 20 V4 M3 8 L9 4 L15 7 L21 2",
 "Sleep" to "M2 20 V7 M2 16 H22 V20 M2 12 H20 Q22 12 22 14 V16 M5 12 V9 Q5 7 7 7 H10 Q12 7 12 9 V12",
 "Relax" to "M12 21 C7 16 6 11 12 3 C18 11 17 16 12 21 Z M8 10 L2 8 Q2 20 12 21 Q22 20 22 8 L16 10",
 "Journal" to "M12 6 Q8 3 2 5 V19 Q8 17 12 20 Q16 17 22 19 V5 Q16 3 12 6 V20",
 "settings" to "M9 4 L10 2 H14 L15 4 L17 5 L19 4 L22 9 L20 11 V13 L22 15 L19 20 L17 19 L15 20 L14 22 H10 L9 20 L7 19 L5 20 L2 15 L4 13 V11 L2 9 L5 4 L7 5 Z M15.5 12 A3.5 3.5 0 1 1 8.5 12 A3.5 3.5 0 1 1 15.5 12",
 "moon" to "M12 3 A9 9 0 1 0 21 14 Q10 17 12 3 Z M18 2 V8 M15 5 H21",
 "sun" to "M17 12 A5 5 0 1 1 7 12 A5 5 0 1 1 17 12 M12 2 V4 M12 20 V22 M2 12 H4 M20 12 H22 M5 5 L6.5 6.5 M17.5 17.5 L19 19 M5 19 L6.5 17.5 M17.5 6.5 L19 5",
 "calendar" to "M5 5 H19 Q21 5 21 7 V19 Q21 21 19 21 H5 Q3 21 3 19 V7 Q3 5 5 5 M3 10 H21 M8 3 V7 M16 3 V7 M8 14 H9 M14 14 H15 M8 17 H9",
 "next" to "M9 5 L16 12 L9 19",
 "back" to "M20 12 H4 M11 5 L4 12 L11 19",
 "down" to "M5 9 L12 16 L19 9",
 "up" to "M5 15 L12 8 L19 15",
 "clock" to "M21 12 A9 9 0 1 1 3 12 A9 9 0 1 1 21 12 M12 7 V12 L16 14",
 "person" to "M16 7 A4 4 0 1 0 8 7 A4 4 0 1 0 16 7 M4 21 Q4 14 12 14 Q20 14 20 21",
 "bell" to "M3 17 H21 L19 14 V10 Q19 4 12 4 Q5 4 5 10 V14 Z M12 2 V4 M9 20 Q12 23 15 20",
 "privacy" to "M4 6 L12 2 L20 6 V11 Q20 18 12 22 Q4 18 4 11 Z M8 12 L11 15 L16 9",
 "files" to "M2 6 Q2 4 4 4 H9 L12 7 H20 Q22 7 22 9 V18 Q22 20 20 20 H4 Q2 20 2 18 Z M12 10 V17 M9 14 L12 17 L15 14",
 "pulse" to "M2 12 H7 L10 4 L14 20 L17 12 H22",
 "tune" to "M3 7 H7 M11 7 H21 M3 17 H14 M18 17 H21 M11 7 A2 2 0 1 1 7 7 A2 2 0 1 1 11 7 M18 17 A2 2 0 1 1 14 17 A2 2 0 1 1 18 17",
 "rain" to "M6 14 C0 14 1 7 6 7 C8 0 18 1 18 8 C24 8 24 14 19 14 M9 13 L7 17 M15 13 L13 17 M10 19 L9 21 M16 19 L15 21",
 "waves" to "M2 7 Q5 4 9 7 T16 7 T22 7 M2 12 Q5 9 9 12 T16 12 T22 12 M2 17 Q5 14 9 17 T16 17 T22 17",
 "flame" to "M12 2 C16 6 19 9 19 14 A7 7 0 0 1 5 14 Q5 10 8 8 L9 12 Q13 10 12 2 Z M10 20 Q8 16 12 13 Q16 17 14 20",
 "sound" to "M3 10 V14 M7 6 V18 M12 2 V22 M17 7 V17 M21 10 V14",
 "edit" to "M4 16 L17 3 L21 7 L8 20 L3 21 Z M14 6 L18 10",
 "nap" to "M4 11 H12 L4 20 H12 M13 4 H20 L13 12 H20",
 "play" to "M7 4 L20 12 L7 20 Z",
 "check" to "M4 12 L10 18 L20 6"
)
@Composable fun Glyph(key:String,tint:Color=accent,size:Int=22){
 val path=remember(key){PathParser().parsePathString(paths.getValue(key)).toPath()}
 Canvas(Modifier.size(size.dp)){
  scale(this.size.width/24f,pivot=Offset.Zero){
   drawPath(path,tint,style=Stroke(1.8f,cap=StrokeCap.Round,join=StrokeJoin.Round))
  }
 }
}
@Composable fun Small(text:String,color:Color=secondary){
 Text(text,fontSize=14.sp,lineHeight=20.sp,color=color)
}
@Composable fun Title(text:String){
 Text(text,fontSize=19.sp,lineHeight=25.sp,fontWeight=FontWeight.SemiBold)
}
@Composable fun Big(s:String)=Text(s,fontSize=30.sp,lineHeight=37.sp,letterSpacing=(-.7).sp,fontWeight=FontWeight.SemiBold)
@Composable fun CardBox(block:@Composable ColumnScope.()->Unit){
 Column(Modifier.fillMaxWidth().clip(panel).background(plate.copy(.95f)).border(1.dp,secondary.copy(.10f),panel)
  .padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=block)
}
@Composable fun Go(s:String,action:()->Unit)=Button(action,Modifier.fillMaxWidth().heightIn(min=54.dp),shape=RoundedCornerShape(18.dp)){
 Text(s,fontSize=16.sp,fontWeight=FontWeight.SemiBold,textAlign=TextAlign.Center)
}
@Composable fun Badge(icon:String,tint:Color=accent){
 val color=if(darkUi)tint else lerp(tint,darkInk,.44f)
 Box(Modifier.size(41.dp).background(color.copy(.13f),RoundedCornerShape(14.dp)),contentAlignment=Alignment.Center){Glyph(icon,color,21)}
}
@Composable fun LinkRow(icon:String,name:String,description:String="",tint:Color=accent,arrow:String="next",click:()->Unit){
 Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).clickable(onClick=click).heightIn(min=56.dp).padding(vertical=5.dp),horizontalArrangement=Arrangement.spacedBy(13.dp),verticalAlignment=Alignment.CenterVertically){
  Badge(icon,tint)
  Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
   Text(name,fontSize=16.sp,fontWeight=FontWeight.Medium,lineHeight=22.sp)
   if(description.isNotBlank())Small(description)
  }
  Glyph(arrow,secondary,16)
 }
}
@Composable fun Fold(icon:String,name:String,description:String="",content:@Composable ()->Unit){
 var open by rememberSaveable{mutableStateOf(false)}
 Column(Modifier.fillMaxWidth().clip(panel).background(plate.copy(.95f)).padding(horizontal=18.dp,vertical=9.dp)){
  LinkRow(icon,name,description,arrow=if(open)"up" else "down"){open=!open}
  if(open)Column(Modifier.padding(vertical=10.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){content()}
 }
}
@Composable fun Segments(options:List<String>,selected:Int,change:(Int)->Unit){
 Row(Modifier.fillMaxWidth().background(plate,panel).padding(4.dp)){
  options.forEachIndexed{i,label->
   val active=i==selected
   Box(Modifier.weight(1f).clip(CircleShape).background(if(active)accent.copy(.20f) else Color.Transparent)
    .selectable(active,role=Role.Tab){change(i)}.heightIn(min=45.dp).padding(horizontal=3.dp),contentAlignment=Alignment.Center){
    Text(label,color=if(active)accent else secondary,fontSize=14.sp,lineHeight=18.sp,textAlign=TextAlign.Center,fontWeight=if(active)FontWeight.Bold else FontWeight.Normal)
   }
  }
 }
}
@Composable fun Dock(page:String,go:(String)->Unit){
 Row(Modifier.fillMaxWidth().background(if(darkUi)Color(0xff121a30) else Color.White).padding(horizontal=6.dp,vertical=8.dp)){
  tabs.forEach{tab->
   val active=page==tab
   val color=if(active)accent else secondary
   Column(Modifier.weight(1f).clip(panel).selectable(active,role=Role.Tab){go(tab)}.padding(vertical=2.dp),horizontalAlignment=Alignment.CenterHorizontally){
    Box(Modifier.width(56.dp).height(35.dp).background(if(active)accent.copy(.17f) else Color.Transparent,CircleShape),contentAlignment=Alignment.Center){Glyph(tab,color,23)}
    Text(tab,color=color,fontSize=12.sp,lineHeight=18.sp,fontWeight=if(active)FontWeight.SemiBold else FontWeight.Normal)
   }
  }
 }
}
@Composable fun Header(page:String,back:()->Unit,settings:()->Unit){
 Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){
  if(page !in tabs&&page!="Welcome"){
   IconButton(back,Modifier.semantics{contentDescription="Back"}){Glyph("back",LocalContentColor.current)}
  }
  if(page in tabs||page in setupPages){
   if(page in tabs||page=="Welcome")Glyph("moon",accent,21)
   Text("NOCTRA",Modifier.padding(start=8.dp),letterSpacing=3.sp,fontWeight=FontWeight.SemiBold,fontSize=14.sp)
  }else Text(if(page in settingPages)"Settings" else "Noctra",color=secondary,fontWeight=FontWeight.Medium)
  Spacer(Modifier.weight(1f))
  if(page in tabs)IconButton(settings,Modifier.background(plate.copy(.65f),CircleShape).semantics{contentDescription="Settings"}){Glyph("settings",LocalContentColor.current,21)}
 }
}
