package com.repostore.app.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.repostore.app.ui.theme.*

@Composable
internal fun Code(text:String, modifier:Modifier=Modifier, color:Color=LocalContentColor.current) {
    Text(text,modifier,color,fontFamily=FontFamily.Monospace,fontSize=12.sp,lineHeight=16.sp,
        fontWeight=FontWeight.Medium,maxLines=1,overflow=TextOverflow.Ellipsis)
}

@Composable
internal fun Tag(text:String,fill:Color,modifier:Modifier=Modifier) {
    val shape=RoundedCornerShape(3.dp)
    Code(text,modifier.background(fill,shape).border(1.dp,Ink,shape)
        .padding(horizontal=6.dp,vertical=2.dp),Ink)
}

@Composable
internal fun Masthead(first:String, second:String, tag:String, count:Int, noun:String,
    extra:Int?=null, extraLabel:String="updates waiting") {
    val reduced = LocalAppearance.current.reduced
    val arrival = remember { Animatable(if(reduced) 1f else 0f) }
    LaunchedEffect(reduced) {
        if(reduced) arrival.snapTo(1f) else arrival.animateTo(1f,tween(340))
    }
    val scheme=MaterialTheme.colorScheme
    val hue=scheme.secondaryContainer
    Column(verticalArrangement=Arrangement.spacedBy(Small)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(Small)) {
            Text(buildAnnotatedString {
                append("$first ")
                withStyle(SpanStyle(color=scheme.primary,fontFamily=FontFamily.Serif,
                    fontStyle=FontStyle.Italic,fontWeight=FontWeight.Normal,letterSpacing=(-1.5).sp)) { append(second) }
            }, Modifier.weight(1f,fill=false),style=MaterialTheme.typography.displayLarge,
                fontSize=38.sp,lineHeight=42.sp,letterSpacing=(-1.8).sp)
            Tag(tag,hue,Modifier.graphicsLayer {
                val progress=arrival.value
                rotationZ=-10f+progress*8f
                scaleX=.75f+progress*.25f
                scaleY=scaleX
                alpha=progress
            })
        }
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(Tiny)) {
            fun Modifier.marker()=drawBehind {
                val w=size.width*arrival.value
                val h=size.height
                drawPath(Path().apply {
                    moveTo(0f,h*.14f); lineTo(w,0f); lineTo(w,h*.86f); lineTo(0f,h); close()
                },hue)
            }.padding(horizontal=Tiny)
            Code(count.toString(),Modifier.marker(),Ink)
            Text(noun,style=MaterialTheme.typography.bodyMedium)
            if(extra!=null) {
                Code(extra.toString(),Modifier.padding(start=Tiny).marker(),Ink)
                Text(extraLabel,style=MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
internal fun Rule() = Perforation(MaterialTheme.colorScheme.onSurface.copy(alpha=.35f))

// Decorative bars derived from the repository identifier. Never a verification mark.
@Composable
internal fun RepoBars(id:String, modifier:Modifier, ink:androidx.compose.ui.graphics.Color=Ink) {
    if(id.isEmpty()) return
    Canvas(modifier.height(30.dp)) {
        val unit=size.width/128f
        var x=0
        for(i in 0..63) {
            val width=1+((id[i%id.length].code shr (i%4)) and 3)
            drawRect(ink,Offset(x*unit,0f),Size(minOf(width,128-x)*unit,
                if(i%8==0) size.height else size.height*.87f))
            x+=width+if(i%4==0) 2 else 1
            if(x>=128) break
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun TimelineRow(id:String, version:String?, avatar:String, hue:Color,
    first:Boolean,last:Boolean,hold:()->Unit,open:()->Unit) {
    val colors=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).combinedClickable(onClick=open,onLongClickLabel="Repository actions",onLongClick=hold),
        verticalAlignment=Alignment.CenterVertically) {
        Canvas(Modifier.width(27.dp).fillMaxHeight()) {
            val center=Offset(9.dp.toPx(),size.height/2)
            val width=1.5.dp.toPx()
            drawLine(colors.onSurface,center.copy(y=if(first) center.y else 0f),
                center.copy(y=if(last) center.y else size.height),width)
            drawCircle(hue,6.dp.toPx(),center)
            drawCircle(colors.onSurface,6.dp.toPx(),center,style=Stroke(width))
        }
        Row(Modifier.weight(1f).heightIn(min=64.dp).drawBehind {
            drawLine(colors.outline, Offset(0f,size.height),Offset(size.width,size.height),
                1.dp.toPx(),pathEffect=PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(),4.dp.toPx())))
        },verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(Gap)) {
            AppIcon(id,34.dp,avatar)
            Column(Modifier.weight(1f)) {
                Text(displayName(id),style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                Code(version ?: id,color=colors.onSurfaceVariant)
            }
            Text("↗",fontSize=22.sp)
        }
    }
}
