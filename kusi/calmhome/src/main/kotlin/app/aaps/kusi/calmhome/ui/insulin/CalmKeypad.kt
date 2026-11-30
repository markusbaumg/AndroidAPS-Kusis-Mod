package app.aaps.kusi.calmhome.ui.insulin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.insulin.KeypadRules
import app.aaps.kusi.calmhome.ui.LocalCalmColors

/**
 * KUSI: insulin flow (FINAL_SPEC S1 #6, ENGINEERING_PLAN §5). The Calm keypad: 3 × 4, 1–9, [Clear or ","] [0] [⌫].
 * The system keyboard never opens, so nothing covers the answer. Keys 46 dp (44 at font ≥ 1,15) with a pitch of at
 * least 50 dp. What a key does is [KeypadRules]'.
 */
@Composable
internal fun CalmKeypad(separator: Boolean, onKey: (KeypadRules.Key) -> Unit, modifier: Modifier = Modifier) {
    val c = LocalCalmColors.current
    val large = LocalDensity.current.fontScale >= 1.15f
    val keyH = if (large) 44.dp else 46.dp
    val gap = if (large) 5.dp else 6.dp
    val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))
    val clear = stringResource(R.string.kusi_ins_key_clear)
    val back = stringResource(R.string.kusi_ins_key_back)
    val sepLabel = stringResource(R.string.kusi_ins_key_separator)
    Column(modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
        @Composable
        fun Key(label: String?, tag: String, a11y: String?, modifier: Modifier, onClick: () -> Unit, content: (@Composable () -> Unit)? = null) {
            Box(
                modifier
                    .height(keyH)
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.surface2)
                    .border(1.dp, c.hair, RoundedCornerShape(14.dp))
                    .clickable(onClick = onClick)
                    .semantics {
                        role = Role.Button
                        a11y?.let { contentDescription = it }
                    }
                    .testTag(KEY_TAG + tag),
                contentAlignment = Alignment.Center
            ) {
                if (content != null) content()
                else Text(label ?: "", color = c.text, fontSize = if (label != null && label.length > 1) 15.sp else 24.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { d -> Key(d, d, null, Modifier.weight(1f), { onKey(KeypadRules.Key.Digit(d.toInt())) }) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (separator) Key(KeypadRules.SEP.toString(), "sep", sepLabel, Modifier.weight(1f), { onKey(KeypadRules.Key.Sep) })
            else Key(clear, "clear", null, Modifier.weight(1f), { onKey(KeypadRules.Key.Clear) })
            Key("0", "0", null, Modifier.weight(1f), { onKey(KeypadRules.Key.Digit(0)) })
            Key(null, "back", back, Modifier.weight(1f), { onKey(KeypadRules.Key.Back) }) {
                Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = null, tint = c.text, modifier = Modifier.size(24.dp))
            }
        }
    }
}

internal const val KEY_TAG = FlowTags.KEY_PREFIX
