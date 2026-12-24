package org.pawtrace.core.designsystem.component

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.R

/**
 * The name of a screen, at the top.
 *
 * @param onBack goes to the previous screen. The first screen of a tab has none.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TitleBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) = TopAppBar(
    title = { Text(title, Modifier.semantics { heading() }) },
    modifier = modifier,
    navigationIcon = {
        if (onBack != null) {
            IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.go_back)) }
        }
    },
    actions = actions,
    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
)
