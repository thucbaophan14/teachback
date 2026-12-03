package app.viva.ui.teacher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import app.viva.model.MisconceptionStat
import app.viva.model.StudentRow
import app.viva.teacher.AgreementStrength
import app.viva.ui.common.Callout
import app.viva.ui.common.Eyebrow
import app.viva.ui.common.MappingRow
import app.viva.ui.common.Tag
import app.viva.ui.common.TagStyle
import app.viva.ui.common.VivaCard
import app.viva.ui.common.VivaColors
import app.viva.ui.common.label

// Cards of the class results page (SPEC 5.3, 5.6, 5.7), kept apart from the page layout.

@Composable
internal fun Misconceptions(misconceptions: List<MisconceptionStat>) {
    if (misconceptions.isEmpty()) return
    Callout {
        Eyebrow("MISCONCEPTIONS")
        misconceptions.forEach { stat ->
            Text("${stat.count} × ${stat.text}", style = MaterialTheme.typography.bodyLarge)
            if (stat.otherWordings.isNotEmpty()) {
                Text(
                    "Also said as: " + stat.otherWordings.joinToString(" · ") { "“$it”" },
                    style = MaterialTheme.typography.bodySmall,
                    color = VivaColors.Muted,
                )
            }
        }
    }
}

@Composable
internal fun ClassAnalogies(analogies: List<AnalogyItem>, onAttempt: (StudentRow) -> Unit) {
    if (analogies.isEmpty()) return
    Eyebrow("ANALOGIES FROM THE CLASS")
    Text(
        "Reuse the ones that hold up in class. The others show where the idea breaks for students.",
        style = MaterialTheme.typography.bodyMedium,
        color = VivaColors.Muted,
    )
    analogies.forEach { item -> ClassAnalogyCard(item, onOpen = { onAttempt(item.row) }) }
}

/** One student's analogy with its mappings; click to open the attempt. */
@Composable
private fun ClassAnalogyCard(item: AnalogyItem, onOpen: () -> Unit) {
    val analogy = item.analogy
    VivaCard(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
        borderColor = if (item.holdsUp) VivaColors.Blue else VivaColors.Line,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(item.row.displayName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            if (item.holdsUp) Tag("Holds up", TagStyle.Ok) else Tag("Breaks where it matters", TagStyle.Strong)
        }
        Text("“${analogy.quote}”", style = MaterialTheme.typography.bodyLarge, fontStyle = FontStyle.Italic)
        analogy.mappings.forEach { MappingRow(it) }
        analogy.breaksDownAt?.let {
            Text("Stops matching: $it", style = MaterialTheme.typography.bodyMedium, color = VivaColors.Muted)
        }
        analogy.revealedMisconception?.takeIf { it.isNotBlank() }?.let { Tag("Shows: $it", TagStyle.Strong) }
    }
}

/** Agreement between the AI and the teacher on the points the teacher checked. */
@Composable
internal fun AgreementCard(agreement: AgreementView) {
    VivaCard {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${agreement.percent}%", style = MaterialTheme.typography.headlineMedium, color = VivaColors.Blue)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "The AI agrees with you on ${agreement.agreed} of the ${agreement.checked} points you checked.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                val kappa = agreement.kappa?.let { "Cohen's κ $it" }
                val strength = agreement.strength?.let { "${it.label()} agreement beyond chance" }
                listOfNotNull(kappa, strength).takeIf { it.isNotEmpty() }?.let {
                    Text(it.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = VivaColors.Muted)
                }
            }
        }
        agreement.disagreements.forEach { pair ->
            val ai = pair.ai.label().lowercase()
            val teacher = pair.teacher.label().lowercase()
            Text(
                "${pair.count} × the AI said $ai, you said $teacher",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

private fun AgreementStrength.label(): String = when (this) {
    AgreementStrength.POOR -> "No"
    AgreementStrength.SLIGHT -> "Slight"
    AgreementStrength.FAIR -> "Fair"
    AgreementStrength.MODERATE -> "Moderate"
    AgreementStrength.SUBSTANTIAL -> "Substantial"
    AgreementStrength.ALMOST_PERFECT -> "Almost perfect"
}
