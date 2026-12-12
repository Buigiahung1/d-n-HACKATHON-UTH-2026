package com.uth.smsguard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uth.antiscam.core.model.Risk

internal val UthBlue = Color(0xFF1554E8)
internal val UthMuted = Color(0xFF526889)
internal val UthLine = Color(0xFFD8E2F1)

@Composable
internal fun Glyph(id: Int, tint: Color = UthMuted, size: Int = 22) {
    Icon(painterResource(id), null, Modifier.size(size.dp), tint)
}

@Composable
internal fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape=RoundedCornerShape(20.dp),
        color=Color.White, border=BorderStroke(1.dp,UthLine)) {
        Column(Modifier.padding(16.dp), verticalArrangement=Arrangement.spacedBy(10.dp), content=content)
    }
}

@Composable
internal fun MenuRow(title: String, detail: String, icon: Int, onClick: () -> Unit) {
    Surface(onClick=onClick, modifier=Modifier.fillMaxWidth(), shape=RoundedCornerShape(18.dp),
        color=Color.White, border=BorderStroke(1.dp,UthLine)) {
        Row(Modifier.padding(14.dp), verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).background(Color(0xFFE8EEFF),RoundedCornerShape(14.dp)),
                contentAlignment=Alignment.Center) { Glyph(icon,UthBlue) }
            Column(Modifier.weight(1f), verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(title,fontWeight=FontWeight.SemiBold)
                if(detail.isNotBlank()) Text(detail,color=UthMuted,style=MaterialTheme.typography.bodySmall)
            }
            Text("›",color=UthMuted,fontSize=24.sp)
        }
    }
}

@Composable
internal fun MenuRow(title: String, icon: Int, onClick: () -> Unit) {
    Surface(onClick=onClick, modifier=Modifier.fillMaxWidth(), shape=RoundedCornerShape(18.dp),
        color=Color.White, border=BorderStroke(1.dp,UthLine)) {
        Row(Modifier.padding(14.dp), verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).background(Color(0xFFE8EEFF),RoundedCornerShape(14.dp)),
                contentAlignment=Alignment.Center) { Glyph(icon,UthBlue) }
            Text(title,Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
            Text("›",color=UthMuted,fontSize=24.sp)
        }
    }
}

@Composable
internal fun Hint(text: String, positive: Boolean = false) {
    Surface(color=if(positive) Color(0xFFDDF8EF) else Color(0xFFE8EEF6),
        shape=RoundedCornerShape(16.dp), modifier=Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Glyph(if(positive) R.drawable.uth_shield else R.drawable.uth_info,
                if(positive) Color(0xFF087561) else UthMuted,20)
            Text(text,color=if(positive) Color(0xFF087561) else UthMuted,style=MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun Hero(eyebrow: String,title: String,subtitle: String,action: String? = null,onClick: () -> Unit = {}) {
    Box(Modifier.fillMaxWidth().background(
        Brush.linearGradient(listOf(Color(0xFF0A1930),Color(0xFF163D7A),Color(0xFF128597))),
        RoundedCornerShape(20.dp))) {
        Canvas(Modifier.align(Alignment.CenterEnd).size(150.dp)) {
            for (radius in listOf(30f,45f,63f,82f)) {
                drawCircle(Color(0xFF69E4DA).copy(alpha=.2f),radius.dp.toPx(),
                    center=Offset(size.width*.60f,size.height*.50f),style=Stroke(1.dp.toPx()))
            }
        }
        Box(Modifier.align(Alignment.CenterEnd).width(120.dp),contentAlignment=Alignment.Center) {
            Glyph(R.drawable.uth_shield,Color(0xFF80F0E5),44)
        }
        Column(Modifier.padding(20.dp).padding(end=75.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(eyebrow,color=Color(0xFF8FEADC),fontSize=10.sp,fontWeight=FontWeight.Bold,letterSpacing=1.sp)
            if(title.isNotBlank()) Text(title,color=Color.White,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
            if(subtitle.isNotBlank()) Text(subtitle,color=Color(0xFFC6D6EC),style=MaterialTheme.typography.bodyMedium)
            if(action!=null) OutlinedButton(onClick,border=BorderStroke(1.dp,Color(0xFFC6D6EC))) {
                Text(action,color=Color(0xFF9DF2E5),fontSize=12.sp)
            }
        }
    }
}

internal fun Risk.tint(): Color = when(this) {
    Risk.HIGH -> Color(0xFFBA1B26)
    Risk.CAUTION -> Color(0xFF925100)
    Risk.INSUFFICIENT -> Color(0xFF526889)
    Risk.NO_SIGNAL -> Color(0xFF087561)
}

@Composable
internal fun RiskBadge(risk: Risk) {
    Surface(color=risk.tint().copy(alpha=.09f),shape=RoundedCornerShape(10.dp)) {
        Row(Modifier.padding(horizontal=10.dp,vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            Glyph(if(risk==Risk.HIGH || risk==Risk.CAUTION) R.drawable.uth_warning else R.drawable.uth_shield,risk.tint(),16)
            Text(risk.displayName(),color=risk.tint(),fontSize=12.sp,fontWeight=FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun SecondaryAction(label: String,onClick: () -> Unit) {
    OutlinedButton(onClick,Modifier.fillMaxWidth().heightIn(min=48.dp),
        shape=RoundedCornerShape(18.dp),border=BorderStroke(1.dp,Color(0xFFBCD0EF)),
        colors=ButtonDefaults.outlinedButtonColors(containerColor=Color.White)) { Text(label) }
}

