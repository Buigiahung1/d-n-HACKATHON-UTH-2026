package com.uth.smsguard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun ZaloConnectScreen(
    onScanClick: () -> Unit,
    onBackClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Kết nối với Zalo", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10213E))
        Image(
            painter = painterResource(R.drawable.logo_zalo),
            contentDescription = "Logo Zalo",
            modifier = Modifier.fillMaxWidth().height(44.dp)
        )
        Column(
            modifier = Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(20.dp))
                .border(1.dp, UthLine, RoundedCornerShape(20.dp)).padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Mã QR mẫu", fontWeight = FontWeight.SemiBold, color = Color(0xFF10213E))
            QrDemoPlaceholder()
            Text(
                "Tính năng kết nối sẽ được cập nhật sau.",
                color = UthMuted,
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall
            )
        }
        Text("Quét mã QR để kết nối", fontWeight = FontWeight.SemiBold, color = Color(0xFF10213E))
        Button(
            onClick = onScanClick,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = UthBlue)
        ) {
            Glyph(R.drawable.uth_qr, Color.White, 20)
            Text("  Quét mã QR", fontWeight = FontWeight.Medium)
        }
        OutlinedButton(
            onClick = onBackClick,
            modifier = Modifier.fillMaxWidth().height(44.dp),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) {
            Text("Quay lại màn hình Cài Đặt")
        }
    }
}

@Composable
private fun QrDemoPlaceholder() {
    Box(
        modifier = Modifier.size(224.dp).background(Color.White, RoundedCornerShape(12.dp))
            .border(1.dp, UthLine, RoundedCornerShape(12.dp)).padding(12.dp)
            .semantics { contentDescription = "Mã QR mẫu minh họa, không thể quét" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.matchParentSize()) { drawDemoModules() }
        Text(
            "DEMO",
            modifier = Modifier.background(Color.White, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
            color = UthBlue,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

private fun DrawScope.drawDemoModules() {
    val cells = 29
    val cell = size.width / cells
    val dark = Color(0xFF10213E)
    for (y in 0 until cells) for (x in 0 until cells) {
        val inFinder = finderValue(x, y, 0, 0) || finderValue(x, y, cells - 7, 0) ||
            finderValue(x, y, 0, cells - 7)
        val inFinderArea = (x < 8 && y < 8) || (x >= cells - 8 && y < 8) || (x < 8 && y >= cells - 8)
        val filled = when {
            inFinder -> true
            inFinderArea -> false
            else -> (x * 13 + y * 7 + x * y) % 5 < 2
        }
        if (filled) drawRect(dark, androidx.compose.ui.geometry.Offset(x * cell, y * cell),
            androidx.compose.ui.geometry.Size(cell * .82f, cell * .82f))
    }
    drawFinder(0, 0, cell, dark)
    drawFinder(cells - 7, 0, cell, dark)
    drawFinder(0, cells - 7, cell, dark)
}

private fun finderValue(x: Int, y: Int, left: Int, top: Int): Boolean {
    val dx = x - left
    val dy = y - top
    if (dx !in 0..6 || dy !in 0..6) return false
    return dx == 0 || dx == 6 || dy == 0 || dy == 6 || (dx in 2..4 && dy in 2..4)
}

private fun DrawScope.drawFinder(left: Int, top: Int, cell: Float, color: Color) {
    val origin = androidx.compose.ui.geometry.Offset(left * cell, top * cell)
    val size = androidx.compose.ui.geometry.Size(7 * cell, 7 * cell)
    drawRect(color, origin, size)
    drawRect(Color.White, androidx.compose.ui.geometry.Offset(origin.x + cell, origin.y + cell),
        androidx.compose.ui.geometry.Size(5 * cell, 5 * cell))
    drawRect(color, androidx.compose.ui.geometry.Offset(origin.x + 2 * cell, origin.y + 2 * cell),
        androidx.compose.ui.geometry.Size(3 * cell, 3 * cell))
}
