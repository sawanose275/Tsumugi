package com.tsumugi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.tsumugi.app.ui.theme.*

internal data class SourceGuide(
    val tab: String,
    val add: String,
    val instruction: String,
    val tip: String,
    val formats: String,
    val placeholder: String
)

internal fun sourceGuide(reading: Boolean, s: TsumugiStrings): SourceGuide = if (reading) {
    SourceGuide(s.readTab, s.addReading, s.readHint, s.readTip,
        "Kotatsu (.jar) · index.pb · repo.json · index.min.json", "https://…/index.min.json")
} else {
    SourceGuide(s.videoTab, s.addVideo, s.videoHint, s.videoTip,
        "manifest.json · JavaScript · index.pb · repo.json · index.min.json",
        "https://…/manifest.json")
}

@Composable
internal fun SourceActions(addLabel: String, manage: String?, onManage: () -> Unit, onAdd: () -> Unit) {
    val p = LocalTsumugiPalette.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().clip(CircleShape).background(p.accent).clickable(onClick = onAdd)
            .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Add, null, tint = p.accentText, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(addLabel, style = TsumugiType.subheadMedium, color = p.accentText)
        }
        if (manage != null) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onManage)
                .heightIn(min = 44.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(manage, Modifier.weight(1f), style = TsumugiType.subheadMedium, color = p.label)
                Text("›", style = TsumugiType.headline, color = p.accent)
            }
        }
    }
}

@Composable
internal fun SourceHelp(guide: SourceGuide, label: String) {
    val p = LocalTsumugiPalette.current
    var expanded by remember(guide) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.fill)) {
        Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f),
                style = TsumugiType.subheadMedium, color = p.label)
            Text(if (expanded) "−" else "+", style = TsumugiType.headline, color = p.accent)
        }
        if (expanded) {
            Text(guide.formats, Modifier.padding(horizontal = 14.dp), style = TsumugiType.body, color = p.labelSecondary)
            Text(guide.tip, Modifier.padding(14.dp), style = TsumugiType.body, color = p.labelSecondary)
        }
    }
}
