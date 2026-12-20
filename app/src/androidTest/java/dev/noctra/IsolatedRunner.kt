package dev.noctra

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.runner.AndroidJUnitRunner

class IsolatedRunner:AndroidJUnitRunner(){
 override fun newApplication(cl:ClassLoader,name:String,context:Context):Application{
  check(context.packageName.endsWith(".sandbox"))
  return super.newApplication(cl,TestApplication::class.java.name,context)
 }
}

class TestApplication:Noctra(){
 override val db by lazy{Room.inMemoryDatabaseBuilder(this,Store::class.java).build()}
 override fun getSharedPreferences(name:String?,mode:Int):android.content.SharedPreferences{
  return super.getSharedPreferences(if(name=="options")"instrumentation-options" else name,mode)
 }
 override fun onCreate(){
  getSharedPreferences("options",MODE_PRIVATE).edit().clear().apply()
  super.onCreate()
 }
}
