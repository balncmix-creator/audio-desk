package com.balnc.audioddesk

import android.app.Activity
import android.app.AlertDialog
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.EditText
import android.widget.Toast
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject

/** Explicitly opted-in local notification previews. No persistence of message
 * contents, no notification history, no network or account credentials. */
internal class NativeRecentNotifications(private val activity:Activity){
    private val prefs=activity.getSharedPreferences("recent_notification_privacy",Context.MODE_PRIVATE)
    private val keyguard=activity.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    private val manager=activity.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val component=ComponentName(activity,AudioDeskMediaAccessService::class.java)
    val enabled get()=prefs.getBoolean("preview_enabled",false)
    fun granted():Boolean=if(Build.VERSION.SDK_INT>=27)manager.isNotificationListenerAccessGranted(component)
        else Settings.Secure.getString(activity.contentResolver,"enabled_notification_listeners").orEmpty()
            .split(':').any{ComponentName.unflattenFromString(it)==component}
    private fun unlocked()=!keyguard.isKeyguardLocked&&!keyguard.isDeviceLocked
    private fun allowed()=enabled&&granted()&&unlocked()&&!activity.isFinishing&&!activity.isDestroyed
    fun settings(changed:()->Unit){
        val dialog=AlertDialog.Builder(activity).setTitle("Recent app notifications")
            .setMessage("Show notification sender and message previews beneath recent or favorite apps while Audio Desk is open and the phone is unlocked. Reply uses the app's own notification reply action. Messages are not saved or uploaded. You can turn previews off at any time.")
            .setNegativeButton("Cancel",null)
        if(enabled)dialog.setNeutralButton("Turn off"){_,_->prefs.edit().putBoolean("preview_enabled",false).apply();changed()}
        dialog.setPositiveButton(if(enabled)"Notification access" else "Enable previews"){_,_->
            prefs.edit().putBoolean("preview_enabled",true).apply();changed()
            if(!granted())try{activity.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}catch(_:Exception){message("Notification settings unavailable")}
        }.show()
    }
    private fun eligible(n:StatusBarNotification):Boolean{
        val notification=n.notification
        return notification.visibility!=Notification.VISIBILITY_SECRET&&
            notification.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE)==0&&
            n.packageName!=activity.packageName
    }
    private fun replyAction(n:StatusBarNotification):Notification.Action?=n.notification.actions?.firstOrNull{a->
        a.actionIntent!=null&&a.actionIntent.creatorPackage==n.packageName&&
        a.remoteInputs?.any{it.allowFreeFormInput}==true
    }
    private fun records(packages:Set<String>)=if(allowed())AudioDeskMediaAccessService.activeEntries()
        .filter{it.packageName in packages&&eligible(it)}.sortedByDescending{it.postTime} else emptyList()
    fun previews(packages:Set<String>):JSONObject{
        val groups=JSONObject()
        if(allowed()&&packages.isNotEmpty())for((pkg,entries)in records(packages).groupBy{it.packageName}){
            val rows=JSONArray()
            for(n in entries.take(2)){
                val extras=n.notification.extras
                val title=extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.take(100).orEmpty()
                val body=(extras.getCharSequence(Notification.EXTRA_TEXT)?:extras.getCharSequence(Notification.EXTRA_BIG_TEXT))?.toString()?.take(300).orEmpty()
                if(title.isBlank()&&body.isBlank())continue
                rows.put(JSONObject().put("key",n.key).put("title",title).put("text",body).put("reply",replyAction(n)!=null))
            }
            if(rows.length()>0)groups.put(pkg,rows)
        }
        return JSONObject().put("enabled",enabled).put("granted",granted()).put("groups",groups)
    }
    fun reply(pkg:String,key:String,changed:()->Unit){
        if(!allowed()||!activity.hasWindowFocus())return
        val n=records(setOf(pkg)).firstOrNull{it.key==key}?:return message("Notification is no longer available")
        if(replyAction(n)==null)return message("This notification does not support direct replies")
        val label=try{activity.packageManager.getApplicationLabel(activity.packageManager.getApplicationInfo(pkg,0)).toString()}catch(_:Exception){pkg}
        val title=n.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.take(100).orEmpty()
        val input=EditText(activity).apply{hint="Write a reply";inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE;maxLines=5}
        val container=android.widget.LinearLayout(activity).apply{orientation=android.widget.LinearLayout.VERTICAL;setPadding(24,8,24,8);addView(input)}
        val dialog=AlertDialog.Builder(activity).setTitle("Reply · "+label).setMessage(title.ifBlank{"Reply to this notification"})
            .setView(container).setNegativeButton("Cancel",null).setPositiveButton("Send",null).create()
        dialog.setOnShowListener{
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
                val text=input.text.toString().trim().take(4000)
                if(text.isBlank())return@setOnClickListener
                val live=records(setOf(pkg)).firstOrNull{it.key==key}
                val action=live?.let{replyAction(it)}
                if(action==null){message("Notification is no longer available");dialog.dismiss();changed();return@setOnClickListener}
                try{
                    val inputs=action.remoteInputs.filter{it.allowFreeFormInput}.toTypedArray()
                    val results=Bundle().apply{putCharSequence(inputs.first().resultKey,text)}
                    val intent=Intent()
                    RemoteInput.addResultsToIntent(inputs,intent,results)
                    if(Build.VERSION.SDK_INT>=28)RemoteInput.setResultsSource(intent,RemoteInput.SOURCE_FREE_FORM_INPUT)
                    action.actionIntent.send(activity,0,intent)
                    input.text.clear();dialog.dismiss();message("Reply submitted to "+label);changed()
                }catch(_:Exception){message("Reply could not be sent")}
            }
        }
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        dialog.show();input.requestFocus()
    }
    private fun message(text:String){Toast.makeText(activity,text,Toast.LENGTH_SHORT).show()}
}
