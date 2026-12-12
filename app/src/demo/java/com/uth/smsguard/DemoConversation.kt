package com.uth.smsguard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.uth.smsguard.analysis.RiskLevel

@Composable
internal fun DemoConversation(checks: List<CheckedSms>, modifier: Modifier = Modifier) {
    if (checks.isEmpty()) {
        Box(modifier.padding(horizontal = 28.dp), contentAlignment = Alignment.Center) {
            Text(
                text = "Dán nội dung tin nhắn cần kiểm tra. AntiScam UTH phân tích ngay trên thiết bị.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        return
    }

    val listState = rememberLazyListState()
    LaunchedEffect(checks.size) { listState.scrollToItem(0) }
    LazyColumn(
        modifier = modifier,
        state = listState,
        reverseLayout = true,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(checks.asReversed()) { check ->
            CheckExchange(check)
        }
    }
}

@Composable
private fun CheckExchange(check: CheckedSms) {
    val colors = MaterialTheme.colorScheme
    val warning = check.analysis.riskLevel == RiskLevel.SUSPICIOUS
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            modifier = Modifier.align(Alignment.End).widthIn(max = 440.dp),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 5.dp, bottomStart = 20.dp),
            color = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer,
        ) {
            Text(check.text, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
        }
        Surface(
            modifier = Modifier.widthIn(max = 440.dp).semantics { liveRegion = LiveRegionMode.Polite },
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 5.dp),
            color = if (warning) colors.errorContainer else colors.secondaryContainer,
            contentColor = if (warning) colors.onErrorContainer else colors.onSecondaryContainer,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(check.analysis.riskLevel.label, style = MaterialTheme.typography.titleMedium)
                check.analysis.reasons.forEach { Text("• $it") }
                Text(check.analysis.recommendedAction)
            }
        }
    }
}

@Composable
internal fun DemoMessageInput(draft: String, onDraftChange: (String) -> Unit, onCheck: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = onDraftChange,
                modifier = Modifier.weight(1f),
                label = { Text("Nội dung SMS") },
                maxLines = 4,
                shape = RoundedCornerShape(24.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onCheck() }),
            )
            Button(onClick = onCheck, enabled = draft.isNotBlank()) { Text("Kiểm tra") }
        }
    }
}
