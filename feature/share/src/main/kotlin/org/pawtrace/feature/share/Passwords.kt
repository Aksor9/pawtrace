package org.pawtrace.feature.share

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.codec.PasswordCipher
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.domain.repository.Secret

/** Whether it protects something, or there is none. */
internal val Secret.isShortPassword: Boolean
    get() = revealText().length in 1 until PasswordCipher.MIN_PASSWORD_LENGTH

/** The user has to remember it or to tell it to somebody, so it can be read. */
@Composable
internal fun NewPassword(
    password: Secret,
    help: String,
    onChange: (Secret) -> Unit,
    isEnabled: Boolean = true,
) = OutlinedTextField(
    password.revealText(),
    { onChange(Secret(it)) },
    Modifier.fillMaxWidth(),
    isEnabled,
    label = { Text(stringResource(R.string.share_password_optional)) },
    supportingText = {
        val isShort = password.isShortPassword
        Text(if (isShort) stringResource(R.string.share_password_short, PasswordCipher.MIN_PASSWORD_LENGTH) else help)
    },
    isError = password.isShortPassword,
    keyboardOptions = passwordKeyboard,
    singleLine = true,
)

/** That of a file that has already been made. */
@Composable
internal fun OpenWithPassword(
    question: String,
    working: String,
    unlocking: Unlocking,
    onChange: (Secret) -> Unit,
    onOpen: () -> Unit,
) {
    val canOpen = unlocking.password.revealText().isNotEmpty() && !unlocking.isOpening
    Text(question)
    OutlinedTextField(
        unlocking.password.revealText(),
        { onChange(Secret(it)) },
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.share_password)) },
        supportingText = { unlocking.error?.let { Text(stringResource(it.message)) } },
        isError = unlocking.error != null,
        keyboardOptions = passwordKeyboard,
        keyboardActions = KeyboardActions { if (canOpen) onOpen() },
        singleLine = true,
    )
    if (unlocking.isOpening) Busy(working)
    ActionButtonLarge(stringResource(R.string.share_password_open), onOpen, Modifier.fillMaxWidth(), enabled = canOpen)
}

/** The user is writing the password of something that somebody else made. */
data class Unlocking(
    val password: Secret = Secret(""),
    val isOpening: Boolean = false,
    /** About the last one that they tried. */
    val error: AppError? = null,
)

private val passwordKeyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false)
