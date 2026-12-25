package org.pawtrace.feature.provisioning.setup

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.component.ChoiceRow
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.feature.provisioning.Block
import org.pawtrace.feature.provisioning.R
import java.util.Locale

/** A new node says nothing by radio until it knows which rules it has to follow. */
@Composable
internal fun Region(
    region: RegionChoice,
    onChoose: (String) -> Unit,
) = Block {
    var isChoosing by rememberSaveable { mutableStateOf(false) }
    Notice(stringResource(R.string.region_missing))
    OutlinedButton({ isChoosing = true }, Modifier.fillMaxWidth().heightIn(min = TouchTarget.Critical)) {
        Text(region.chosen ?: stringResource(R.string.region_choose), style = MaterialTheme.typography.titleMedium)
    }
    if (isChoosing) RegionDialog(region, onChoose) { isChoosing = false }
}

@Composable
private fun RegionDialog(
    region: RegionChoice,
    onChoose: (String) -> Unit,
    onClose: () -> Unit,
) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(R.string.region_choose)) },
    text = {
        val language = LocalConfiguration.current.locales[0]
        Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.region_help))
            region.options.forEach { (code, countries) ->
                val names = countries.map { nameOf(it, language) }.sorted().joinToString()
                ChoiceRow(code, isChosen = code == region.chosen, names.ifEmpty { null }) {
                    onClose()
                    onChoose(code)
                }
            }
        }
    },
    confirmButton = {
        TextButton(onClose, Modifier.heightIn(min = TouchTarget.Minimum)) {
            Text(stringResource(R.string.template_close))
        }
    },
)

private fun nameOf(
    country: String,
    language: Locale,
): String =
    Locale
        .Builder()
        .setRegion(country)
        .build()
        .getDisplayCountry(language)
