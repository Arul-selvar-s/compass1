package com.compass.diary.ui.screens.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.diary.data.local.entity.ChecklistEntity
import com.compass.diary.viewmodel.ChecklistField
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** The 2027 challenge: 1 Jan = day 1 … 31 Dec = day 365. */
object ChallengeRange {
    val START: LocalDate = LocalDate.of(2027, 1, 1)
    val END: LocalDate = LocalDate.of(2027, 12, 31)
    const val TOTAL_DAYS = 365

    fun contains(date: LocalDate): Boolean = !date.isBefore(START) && !date.isAfter(END)

    fun dayNumber(date: LocalDate): Int = (ChronoUnit.DAYS.between(START, date) + 1).toInt()
}

/**
 * One horizontal row of check boxes at the top of a day's page.
 * Exercise · Water · Food ×3 on every day, plus Saving on the 2nd of each month.
 */
@Composable
fun DailyChecklistBar(
    date: LocalDate,
    checklist: ChecklistEntity?,
    canEdit: Boolean,
    onChange: (ChecklistField, Boolean) -> Unit
) {
    val items = buildList {
        add(Triple("Exercise", checklist?.exercise == true, ChecklistField.EXERCISE))
        add(Triple("Water", checklist?.water == true, ChecklistField.WATER))
        add(Triple("Food \u00D73", checklist?.food == true, ChecklistField.FOOD))
        if (date.dayOfMonth == 2) add(Triple("Saving", checklist?.saving == true, ChecklistField.SAVING))
    }
    val done = items.count { it.second }

    Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "Day ${ChallengeRange.dayNumber(date)} of ${ChallengeRange.TOTAL_DAYS}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "$done / ${items.size} done",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                items.forEach { (label, checked, field) ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .toggleable(
                                value = checked,
                                enabled = canEdit,
                                role = Role.Checkbox,
                                onValueChange = { onChange(field, it) }
                            )
                            .padding(vertical = 2.dp)
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null, enabled = canEdit)
                        Text(label, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
