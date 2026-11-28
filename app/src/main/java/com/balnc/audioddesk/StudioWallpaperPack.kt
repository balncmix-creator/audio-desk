package com.balnc.audioddesk

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** Import the exact approved pack; no executable archive contents are used. */
internal class StudioWallpaperPack(context:Context):WebViewAssetLoader.PathHandler{
    private val app=context.applicationContext
    private val dir=File(app.filesDir,"approved-wallpapers-v1")
    companion object{
        const val SHA="69086c5c66971ae9cc98461e6ccdc4375e89b1ae798dafe9de62b073f8e45c7f"
        val entries=linkedMapOf(
            "studio-charcoal-curve" to "Charcoal Curve","studio-arc-horizon" to "Arc Horizon",
            "studio-graphite-planes" to "Graphite Planes","studio-soft-arcs" to "Soft Arcs",
            "studio-brushed-horizon" to "Brushed Horizon","studio-concentric-glow" to "Concentric Glow",
            "motion-cymatics" to "Cymatic Bloom","motion-wave" to "Quiet Wave",
            "motion-interference" to "Interference Field","motion-resonance" to "Resonant Form",
            "motion-decay" to "Spectral Decay","motion-phase" to "Phase Current")
    }
    private val names get()=entries.keys.flatMap{listOf("$it.webp","thumbs/$it.webp")}.toSet()
    fun installed()=dir.isDirectory&&names.all{File(dir,it).isFile}
    fun installPack(uri:Uri){
        if(uri.scheme!="content")throw IllegalArgumentException("Choose the original wallpaper ZIP")
        val bytes=app.contentResolver.openInputStream(uri)?.use{it.readNBytesCompat(1_000_000)}
            ?:throw IllegalArgumentException("Cannot read wallpaper ZIP")
        val hash=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it.toInt() and 255)}
        require(hash==SHA){"Choose the original Studio Minimal and Sound in Motion ZIP"}
        if(installed())return
        val stage=File(app.filesDir,"approved-wallpapers-v1-tmp")
        stage.deleteRecursively();stage.mkdirs()
        try{
            ZipInputStream(ByteArrayInputStream(bytes)).use{zip->
                while(true){
                    val item=zip.nextEntry?:break
                    val name=item.name.removePrefix("app/src/main/assets/wallpapers/")
                    if(name in names&&!item.isDirectory){
                        val output=File(stage,name);output.parentFile?.mkdirs()
                        output.writeBytes(zip.readNBytesCompat(150_000))
                    }
                    zip.closeEntry()
                }
            }
            require(names.all{File(stage,it).isFile}){"Incomplete wallpaper pack"}
            if(dir.exists())dir.deleteRecursively()
            check(stage.renameTo(dir)){"Cannot save wallpaper pack"}
        }finally{stage.deleteRecursively()}
    }
    fun catalog():JSONArray{
        val out=JSONArray()
        if(installed())for((id,name)in entries)out.put(JSONObject().put("id",id).put("name",name)
            .put("collection",if(id.startsWith("studio-"))"Studio Minimal" else "Sound in Motion")
            .put("light",false).put("motion","none").put("position","50% center")
            .put("src","/approved-wallpapers/$id.webp").put("thumb","/approved-wallpapers/thumbs/$id.webp"))
        return out
    }
    fun image(id:String):File?=if(id in entries&&installed())File(dir,"$id.webp")else null
    override fun handle(path:String):WebResourceResponse?{
        if(path !in names||!installed())return null
        return try{WebResourceResponse("image/webp",null,File(dir,path).inputStream())}catch(_:Exception){null}
    }
    private fun java.io.InputStream.readNBytesCompat(limit:Int):ByteArray{
        val out=java.io.ByteArrayOutputStream();val buffer=ByteArray(8192)
        while(true){val n=read(buffer);if(n<0)break;require(out.size()+n<=limit){"Wallpaper ZIP exceeds limit"};out.write(buffer,0,n)}
        return out.toByteArray()
    }
}
