package dev.noctra

import android.content.Context
import androidx.glance.*
import androidx.glance.appwidget.*
import androidx.glance.appwidget.action.*
import androidx.glance.action.*
import androidx.glance.layout.*
import androidx.glance.text.*
import androidx.glance.unit.ColorProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first

class WidgetReceiver:GlanceAppWidgetReceiver(){
 override val glanceAppWidget=NightWidget()
}
class ToggleNight:ActionCallback{
 override suspend fun onAction(context:Context,glanceId:GlanceId,parameters:ActionParameters){
  val id=parameters[ActionParameters.Key<String>("session")].orEmpty()
  if(id.isEmpty())context.app.track("Manual") else context.app.track("end",id)
 }
}
class NightWidget:GlanceAppWidget(){
 override suspend fun provideGlance(context:Context,id:GlanceId){
  val rows=context.app.q.nights().first()
  val current=rows.find{it.finish==null}
  val last=rows.firstOrNull{it.finish!=null&&it.source!="Nap"}
  val goal=context.prefs.getInt("goal",480)*MIN
  val label=current?.let{"Since "+stamp(it.start)}?:last?.let{duration(it.end()-it.begin())+" · "+(it.end()-it.begin())*100/goal+"%"}?:"No nights yet"
  provideContent{
   Column(GlanceModifier.fillMaxSize().background(Color(0xff181d39)).padding(12.dp)){
    Text("Noctra  ·  $label",modifier=GlanceModifier.clickable(actionStartActivity<Main>()),style=TextStyle(color=ColorProvider(Color.White)))
    Button(if(current==null)"Start" else "I'm awake",actionRunCallback<ToggleNight>(actionParametersOf(ActionParameters.Key<String>("session") to current?.id.orEmpty())))
   }
  }
 }
}
