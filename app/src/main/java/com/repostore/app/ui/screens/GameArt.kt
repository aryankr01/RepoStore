package com.repostore.app.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas as Raster
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.repostore.app.RepoStoreApp
import com.repostore.app.ui.theme.LocalAppearance
import com.repostore.app.ui.theme.MattePink
import kotlinx.coroutines.*
import kotlin.math.*
import kotlin.random.Random

private fun landscape(seed:Int): Bitmap {
    val random = Random(seed)
    val result = Bitmap.createBitmap(120,75,Bitmap.Config.ARGB_8888)
    val canvas = Raster(result)
    val paint = Paint(0)
    fun block(x:Int,y:Int,w:Int,h:Int,color:Int) {
        paint.color=color or 0xff000000.toInt()
        canvas.drawRect(x.toFloat(),y.toFloat(),(x+w).toFloat(),(y+h).toFloat(),paint)
    }
    val sky = listOf(0x5a4a6a,0x89597e,0xb26a8e,0xe98fa5,0xffb39e,0xffc2a1)
    sky.forEachIndexed { i,c -> block(0,i*8,120,8,c) }
    repeat(28) { block(random.nextInt(120),random.nextInt(23),1,1,0xffd8be) }
    val sun = random.nextInt(36,85)
    for(y in -12..12) {
        val r=sqrt((144-y*y).toDouble()).roundToInt()
        if(y<5 || y%3!=0) block(sun-r,26+y,2*r+1,1,0xffe8ba)
    }
    repeat(10) {
        val x=random.nextInt(120)
        val y=random.nextInt(7,33)
        block(x,y,random.nextInt(6,19),1,0xffc2a1)
        block(x+3,y-1,4,1,0xffc2a1)
    }
    for (layer in 0..1) {
        val phase=random.nextInt(32)
        for(x in 0..119) {
            val ridge=abs((x+phase)%32-16)
            val y=28+layer*9+ridge+(4*sin(x*.17+phase)).roundToInt()
            block(x,y,1,60-y,if(layer==0) 0x895478 else 0x5a4a6a)
            if(layer==0 && ridge<5) block(x,y,1,5-ridge,0xffbaaa)
        }
    }
    block(0,52,120,23,0x885477)
    repeat(68) {
        val y=random.nextInt(52,75)
        val x=sun+random.nextInt(-y+49,y-48)
        block(x,y,random.nextInt(1,8),1,if(y<63) 0xffb59d else 0xf29bab)
    }
    fun pine(x:Int,y:Int,h:Int,c:Int) {
        block(x,y-h,1,h,c)
        for (j in 1 until h-2) {
            val width=(j/4+j%4/2).coerceAtMost(8)
            block(x-width,y-h+j,width*2+1,1,c)
        }
    }
    for (side in 0..1) {
        for (i in 0..46) {
            val x=if(side==0) i else 119-i
            val y=50+i/3+random.nextInt(3)
            block(x,y,1,75-y,0x392f4e)
            if(i%4==0) pine(x,y,random.nextInt(6,17),0x392f4e)
        }
        repeat(7) {
            val x=if(side==0) random.nextInt(30) else random.nextInt(90,120)
            pine(x,75,random.nextInt(19,49),0x211e34)
        }
    }
    for(x in 0..119) {
        val y=68+(4*sin(x*.065+3)).roundToInt()+random.nextInt(3)
        block(x,y,1,75-y,0x1b1a1f)
        if(random.nextInt(5)==0) block(x,y-1,2,1,0xf29bab)
    }
    return result
}

private class ArtFrames(bitmap:Bitmap) {
    val loadedAt = System.currentTimeMillis()
    val frames = listOf(15,24,40,60,120).map {
        Bitmap.createScaledBitmap(bitmap,it,it*5/8,true).asImageBitmap()
    }
}

private val recentArt by lazy { android.util.LruCache<String,ArtFrames>(6) }

internal fun artFrame(elapsed:Float) = (elapsed/.1f).toInt().coerceIn(0,4)

@Composable
internal fun GameArt(repo:String,modifier:Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val calm = LocalAppearance.current.reduced
    var visible by remember { mutableStateOf(false) }
    val seed = repo.hashCode()
    val initial = remember(repo) { recentArt.get(repo) }
    var art by remember(repo) { mutableStateOf(initial) }
    LaunchedEffect(repo) {
        if (initial!=null && System.currentTimeMillis()-initial.loadedAt in 0L until 900_000L)
            return@LaunchedEffect
        val api = (context.applicationContext as RepoStoreApp).container.api
        val screenshot = async { gameScreenshot(repo,api,context.cacheDir) }
        if (initial==null) {
            art=withContext(Dispatchers.Default) { ArtFrames(landscape(seed)) }
        }
        val bitmap=screenshot.await()
        if (bitmap!=null) art=withContext(Dispatchers.Default) { ArtFrames(bitmap) }
        art?.let { recentArt.put(repo,it) }
    }
    var elapsed by remember(art) { mutableFloatStateOf(if(initial==null) 0f else .4f) }
    LaunchedEffect(art,visible,calm,owner) {
        if (calm) elapsed=.4f
        else if (visible) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var previous=withFrameNanos { it }
            while(isActive) {
                val now=withFrameNanos { it }
                elapsed+=((now-previous)*1e-9f).coerceAtMost(.08f)
                previous=now
                if(elapsed>.4f) delay(33)
            }
        }
    }
    Canvas(modifier.onGloballyPositioned { visible=!it.boundsInWindow().isEmpty }) {
        val current = art ?: run {
            drawRect(GamePlum)
            return@Canvas
        }
        val t=if(calm) 0f else elapsed
        val unit=size.width/120
        val margin=if(calm) 0 else (unit*3).roundToInt()
        val dx=(sin(t*.47f)*margin).roundToInt()
        drawImage(current.frames[if(calm) 4 else artFrame(t)],dstOffset=IntOffset(dx-margin,-margin),
            dstSize=IntSize(size.width.roundToInt()+2*margin,size.height.roundToInt()+2*margin),
            filterQuality=FilterQuality.None)
        if(!calm) repeat(12) { i ->
            val phase=(seed and 255)+i*47f
            val x=(phase+sin(t*.65f+i)*5+t*(1+i%3))%126
            val y=(phase*.71f+t*(3+i%4))%80
            val pos=Offset((x-3)*unit,(y-3)*unit)
            drawRect(MattePink,pos,Size(unit*2,unit))
            drawRect(Color(0xFFFFC2A1),pos+Offset(unit,unit),Size(unit,unit))
        }
    }
}
