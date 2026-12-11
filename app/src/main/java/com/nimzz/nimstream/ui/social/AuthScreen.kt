package com.nimzz.nimstream.ui.social

import com.nimzz.nimstream.ui.icons.Fa
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nimzz.nimstream.R
import com.nimzz.nimstream.data.social.isPlausibleEmail
import com.nimzz.nimstream.data.social.isValidUsername
import com.nimzz.nimstream.ui.components.readableWidth
import com.nimzz.nimstream.util.nimViewModel

/** Sign in / sign up / reset password, shown in place of the hub while nobody is signed in. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthContent(modifier: Modifier = Modifier) {
    val vm: AuthViewModel = nimViewModel { c, _ -> AuthViewModel(c.social) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current

    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(username, ui.mode) {
        if (ui.mode != AuthMode.REGISTER) return@LaunchedEffect
        if (username.isNotEmpty()) kotlinx.coroutines.delay(450)
        vm.checkName(username)
    }

    val register = ui.mode == AuthMode.REGISTER
    val forgot = ui.mode == AuthMode.FORGOT
    val emailOk = isPlausibleEmail(email)
    val canSubmit = !ui.busy && emailOk && when (ui.mode) {
        AuthMode.LOGIN -> password.length >= 6
        AuthMode.REGISTER -> password.length >= 8 && isValidUsername(username) && ui.nameCheck != NameCheck.TAKEN
        AuthMode.FORGOT -> true
    }
    val submit = {
        focus.clearFocus()
        when (ui.mode) {
            AuthMode.LOGIN -> vm.signIn(email, password)
            AuthMode.REGISTER -> vm.signUp(email, password, username)
            AuthMode.FORGOT -> vm.recover(email)
        }
    }

    Column(
        modifier
            .readableWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AuthHero()
        Text(
            stringResource(
                when (ui.mode) {
                    AuthMode.LOGIN -> R.string.auth_title_login
                    AuthMode.REGISTER -> R.string.auth_title_register
                    AuthMode.FORGOT -> R.string.auth_title_forgot
                },
            ),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(stringResource(R.string.auth_subtitle), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (!forgot) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !register,
                    onClick = { vm.setMode(AuthMode.LOGIN) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                ) { Text(stringResource(R.string.auth_tab_login)) }
                SegmentedButton(
                    selected = register,
                    onClick = { vm.setMode(AuthMode.REGISTER) },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                ) { Text(stringResource(R.string.auth_tab_register)) }
            }
        }

        ui.notice?.let { notice ->
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.primaryContainer).padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Fa.CheckCircle, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(
                    stringResource(if (notice == AuthNotice.CONFIRM_EMAIL) R.string.auth_notice_confirm else R.string.auth_notice_reset),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }

        OutlinedTextField(
            value = email,
            onValueChange = { email = it.take(120); vm.clearError() },
            label = { Text(stringResource(R.string.auth_email)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = if (forgot) ImeAction.Done else ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }, onDone = { if (canSubmit) submit() }),
            modifier = Modifier.fillMaxWidth(),
        )

        if (register) {
            OutlinedTextField(
                value = username,
                onValueChange = { username = it.filter { c -> c.isLetterOrDigit() || c == '_' }.take(20); vm.clearError() },
                label = { Text(stringResource(R.string.auth_username)) },
                singleLine = true,
                isError = ui.nameCheck == NameCheck.TAKEN || ui.nameCheck == NameCheck.INVALID,
                supportingText = {
                    Text(
                        stringResource(
                            when (ui.nameCheck) {
                                NameCheck.IDLE -> R.string.auth_username_hint
                                NameCheck.CHECKING -> R.string.auth_username_checking
                                NameCheck.FREE -> R.string.auth_username_free
                                NameCheck.TAKEN -> R.string.auth_username_taken
                                NameCheck.INVALID -> R.string.auth_username_invalid
                            },
                        ),
                    )
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (!forgot) {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it.take(72); vm.clearError() },
                label = { Text(stringResource(R.string.auth_password)) },
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            if (showPassword) Fa.VisibilityOff else Fa.Visibility,
                            stringResource(if (showPassword) R.string.auth_password_hide else R.string.auth_password_show),
                        )
                    }
                },
                supportingText = if (register) ({ Text(stringResource(R.string.auth_password_hint)) }) else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canSubmit) submit() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        ui.error?.let {
            Text(stringResource(it.messageRes()), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }

        Button(onClick = { submit() }, enabled = canSubmit, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            if (ui.busy) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp, color = MaterialTheme.colorScheme.onPrimary)
            } else {
                Text(
                    stringResource(
                        when (ui.mode) {
                            AuthMode.LOGIN -> R.string.auth_submit_login
                            AuthMode.REGISTER -> R.string.auth_submit_register
                            AuthMode.FORGOT -> R.string.auth_submit_forgot
                        },
                    ),
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        if (forgot) {
            TextButton(onClick = { vm.setMode(AuthMode.LOGIN) }, Modifier.align(Alignment.CenterHorizontally)) { Text(stringResource(R.string.auth_back_login)) }
        } else if (!register) {
            TextButton(onClick = { vm.setMode(AuthMode.FORGOT) }, Modifier.align(Alignment.CenterHorizontally)) { Text(stringResource(R.string.auth_forgot)) }
        }

        Text(
            stringResource(R.string.auth_privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
    }
}

/** Cyan wash with overlapping rings and a people badge; the one decorative element on the sign-in page. */
@Composable
private fun AuthHero() {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .height(132.dp)
            .clip(MaterialTheme.shapes.extraLarge)
            .background(Brush.linearGradient(listOf(colors.primary, colors.secondary, colors.primaryContainer))),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            val r = size.height
            drawCircle(Color.White.copy(alpha = 0.10f), radius = r * 0.9f, center = Offset(size.width * 0.12f, size.height * 0.05f))
            drawCircle(Color.White.copy(alpha = 0.08f), radius = r * 0.7f, center = Offset(size.width * 0.92f, size.height * 0.95f))
            drawCircle(Color.White.copy(alpha = 0.12f), radius = r * 0.32f, center = Offset(size.width * 0.78f, size.height * 0.2f))
        }
        Box(Modifier.size(64.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
            Icon(Fa.Groups, null, Modifier.size(34.dp), tint = Color.White)
        }
    }
}
