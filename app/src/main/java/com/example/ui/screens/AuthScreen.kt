package com.example.ui.screens

import android.util.Patterns
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.core.sendPasswordReset
import com.example.core.signInWithEmail
import com.example.core.signUpWithEmail
import com.example.data.NexoraPreferences
import com.example.ui.components.NexoraAnimatedLogo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private enum class AuthMode { SIGN_IN, SIGN_UP }

@Composable
fun AuthScreen(
    preferences: NexoraPreferences,
    onAuthTransitionChange: (Boolean) -> Unit,
    onAuthSuccess: (displayName: String?) -> Unit
) {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()

    var mode by remember { mutableStateOf(AuthMode.SIGN_IN) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    // Sign In fields
    var signInEmail by remember { mutableStateOf("") }
    var signInPassword by remember { mutableStateOf("") }
    var signInPasswordVisible by remember { mutableStateOf(false) }
    var rememberMe by remember { mutableStateOf(true) }

    // Sign Up fields
    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var signUpEmail by remember { mutableStateOf("") }
    var signUpPassword by remember { mutableStateOf("") }
    var signUpConfirmPassword by remember { mutableStateOf("") }
    var signUpPasswordVisible by remember { mutableStateOf(false) }
    var signUpConfirmVisible by remember { mutableStateOf(false) }
    var acceptTerms by remember { mutableStateOf(false) }
    var showTermsDialog by remember { mutableStateOf(false) }

    // Forgot Password dialog state
    var showForgotDialog by remember { mutableStateOf(false) }
    var resetEmail by remember { mutableStateOf("") }
    var resetLoading by remember { mutableStateOf(false) }
    var resetError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val savedRemember = preferences.rememberMe.first()
        val savedEmail = preferences.rememberedEmail.first()
        rememberMe = savedRemember
        if (savedRemember && savedEmail.isNotBlank() && signInEmail.isBlank()) {
            signInEmail = savedEmail
        }
    }

    BackHandler(enabled = mode == AuthMode.SIGN_UP && !isLoading) {
        mode = AuthMode.SIGN_IN
        errorMessage = null
        infoMessage = null
    }

    val submitSignIn: () -> Unit = {
        focusManager.clearFocus()
        errorMessage = null
        infoMessage = null
        val trimmedEmail = signInEmail.trim()
        when {
            trimmedEmail.isEmpty() -> errorMessage = "Please enter your email address."
            !Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches() ->
                errorMessage = "Please enter a valid email address."
            signInPassword.isEmpty() -> errorMessage = "Please enter your password."
            else -> {
                isLoading = true
                onAuthTransitionChange(true)
                scope.launch {
                    val result = signInWithEmail(trimmedEmail, signInPassword)
                    result.onSuccess {
                        preferences.setRememberedLogin(rememberMe, trimmedEmail)
                        isLoading = false
                        onAuthSuccess(null)
                        onAuthTransitionChange(false)
                    }.onFailure { err ->
                        isLoading = false
                        onAuthTransitionChange(false)
                        errorMessage = err.message ?: "Sign in failed. Please try again."
                    }
                }
            }
        }
    }

    val submitSignUp: () -> Unit = {
        focusManager.clearFocus()
        errorMessage = null
        infoMessage = null
        val fName = firstName.trim()
        val lName = lastName.trim()
        val trimmedEmail = signUpEmail.trim()
        when {
            fName.isEmpty() -> errorMessage = "Please enter your first name."
            lName.isEmpty() -> errorMessage = "Please enter your last name."
            trimmedEmail.isEmpty() -> errorMessage = "Please enter your email address."
            !Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches() ->
                errorMessage = "Please enter a valid email address."
            signUpPassword.length < 6 ->
                errorMessage = "Password must be at least 6 characters long."
            signUpConfirmPassword != signUpPassword ->
                errorMessage = "Password and Confirm Password do not match."
            !acceptTerms ->
                errorMessage = "Please accept the Terms & Conditions to create your account."
            else -> {
                isLoading = true
                onAuthTransitionChange(true)
                scope.launch {
                    val result = signUpWithEmail(fName, lName, trimmedEmail, signUpPassword)
                    result.onSuccess { fullName ->
                        preferences.setRememberedLogin(true, trimmedEmail)
                        isLoading = false
                        onAuthSuccess(fullName)
                        onAuthTransitionChange(false)
                    }.onFailure { err ->
                        isLoading = false
                        onAuthTransitionChange(false)
                        errorMessage = err.message ?: "Could not create account. Please try again."
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .verticalScroll(scrollState)
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NexoraAnimatedLogo(size = 88.dp)
                Text(
                    text = "Nexora IDE",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Imagine. Code. Build. Deploy.",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                AnimatedContent(
                    targetState = mode,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "auth_mode_transition"
                ) { currentMode ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (currentMode == AuthMode.SIGN_IN) "Welcome Back" else "Create Account",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (currentMode == AuthMode.SIGN_IN) {
                                    "Sign in with your email and password to continue."
                                } else {
                                    "Enter your details to start building with Nexora IDE."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (errorMessage != null) {
                            AuthStatusBanner(
                                message = errorMessage.orEmpty(),
                                isError = true
                            )
                        } else if (infoMessage != null) {
                            AuthStatusBanner(
                                message = infoMessage.orEmpty(),
                                isError = false
                            )
                        }

                        if (currentMode == AuthMode.SIGN_IN) {
                            OutlinedTextField(
                                value = signInEmail,
                                onValueChange = {
                                    signInEmail = it
                                    if (errorMessage != null) errorMessage = null
                                },
                                label = { Text("Email Address") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Email, contentDescription = null)
                                },
                                singleLine = true,
                                enabled = !isLoading,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Next
                                ),
                                keyboardActions = KeyboardActions(
                                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sign_in_email_input")
                            )

                            OutlinedTextField(
                                value = signInPassword,
                                onValueChange = {
                                    signInPassword = it
                                    if (errorMessage != null) errorMessage = null
                                },
                                label = { Text("Password") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Lock, contentDescription = null)
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { signInPasswordVisible = !signInPasswordVisible },
                                        modifier = Modifier.testTag("sign_in_password_toggle")
                                    ) {
                                        Icon(
                                            imageVector = if (signInPasswordVisible) {
                                                Icons.Rounded.VisibilityOff
                                            } else {
                                                Icons.Rounded.Visibility
                                            },
                                            contentDescription = if (signInPasswordVisible) {
                                                "Hide password"
                                            } else {
                                                "Show password"
                                            }
                                        )
                                    }
                                },
                                visualTransformation = if (signInPasswordVisible) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                singleLine = true,
                                enabled = !isLoading,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { submitSignIn() }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sign_in_password_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(enabled = !isLoading) {
                                            rememberMe = !rememberMe
                                        }
                                        .padding(end = 8.dp)
                                        .testTag("remember_me_checkbox")
                                ) {
                                    Checkbox(
                                        checked = rememberMe,
                                        onCheckedChange = if (isLoading) null else { checked ->
                                            rememberMe = checked
                                        }
                                    )
                                    Text(
                                        text = "Remember me",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                TextButton(
                                    onClick = {
                                        resetEmail = signInEmail.trim()
                                        resetError = null
                                        showForgotDialog = true
                                    },
                                    enabled = !isLoading,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("forgot_password_button")
                                ) {
                                    Text(
                                        text = "Forgot Password?",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }

                            Button(
                                onClick = submitSignIn,
                                enabled = !isLoading,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("sign_in_button")
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text(
                                        text = "Sign In",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = firstName,
                                    onValueChange = {
                                        firstName = it
                                        if (errorMessage != null) errorMessage = null
                                    },
                                    label = { Text("First Name") },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Person, contentDescription = null)
                                    },
                                    singleLine = true,
                                    enabled = !isLoading,
                                    shape = RoundedCornerShape(14.dp),
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Words,
                                        imeAction = ImeAction.Next
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onNext = { focusManager.moveFocus(FocusDirection.Right) }
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sign_up_first_name_input")
                                )

                                OutlinedTextField(
                                    value = lastName,
                                    onValueChange = {
                                        lastName = it
                                        if (errorMessage != null) errorMessage = null
                                    },
                                    label = { Text("Last Name") },
                                    singleLine = true,
                                    enabled = !isLoading,
                                    shape = RoundedCornerShape(14.dp),
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Words,
                                        imeAction = ImeAction.Next
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sign_up_last_name_input")
                                )
                            }

                            OutlinedTextField(
                                value = signUpEmail,
                                onValueChange = {
                                    signUpEmail = it
                                    if (errorMessage != null) errorMessage = null
                                },
                                label = { Text("Email Address") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Email, contentDescription = null)
                                },
                                singleLine = true,
                                enabled = !isLoading,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Next
                                ),
                                keyboardActions = KeyboardActions(
                                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sign_up_email_input")
                            )

                            OutlinedTextField(
                                value = signUpPassword,
                                onValueChange = {
                                    signUpPassword = it
                                    if (errorMessage != null) errorMessage = null
                                },
                                label = { Text("Password") },
                                supportingText = { Text("Minimum 6 characters") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Lock, contentDescription = null)
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { signUpPasswordVisible = !signUpPasswordVisible },
                                        modifier = Modifier.testTag("sign_up_password_toggle")
                                    ) {
                                        Icon(
                                            imageVector = if (signUpPasswordVisible) {
                                                Icons.Rounded.VisibilityOff
                                            } else {
                                                Icons.Rounded.Visibility
                                            },
                                            contentDescription = if (signUpPasswordVisible) {
                                                "Hide password"
                                            } else {
                                                "Show password"
                                            }
                                        )
                                    }
                                },
                                visualTransformation = if (signUpPasswordVisible) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                singleLine = true,
                                enabled = !isLoading,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Next
                                ),
                                keyboardActions = KeyboardActions(
                                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sign_up_password_input")
                            )

                            OutlinedTextField(
                                value = signUpConfirmPassword,
                                onValueChange = {
                                    signUpConfirmPassword = it
                                    if (errorMessage != null) errorMessage = null
                                },
                                label = { Text("Confirm Password") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Lock, contentDescription = null)
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { signUpConfirmVisible = !signUpConfirmVisible },
                                        modifier = Modifier.testTag("sign_up_confirm_toggle")
                                    ) {
                                        Icon(
                                            imageVector = if (signUpConfirmVisible) {
                                                Icons.Rounded.VisibilityOff
                                            } else {
                                                Icons.Rounded.Visibility
                                            },
                                            contentDescription = if (signUpConfirmVisible) {
                                                "Hide confirm password"
                                            } else {
                                                "Show confirm password"
                                            }
                                        )
                                    }
                                },
                                visualTransformation = if (signUpConfirmVisible) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                singleLine = true,
                                enabled = !isLoading,
                                isError = signUpConfirmPassword.isNotEmpty() && signUpConfirmPassword != signUpPassword,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { submitSignUp() }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sign_up_confirm_password_input")
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = !isLoading) { acceptTerms = !acceptTerms }
                                    .testTag("sign_up_terms_checkbox"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = acceptTerms,
                                    onCheckedChange = if (isLoading) null else { checked ->
                                        acceptTerms = checked
                                        if (errorMessage != null) errorMessage = null
                                    }
                                )
                                Text(
                                    text = "I accept the ",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Terms & Conditions",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clickable { showTermsDialog = true }
                                        .padding(vertical = 4.dp)
                                )
                            }

                            Spacer(Modifier.height(2.dp))

                            Button(
                                onClick = submitSignUp,
                                enabled = !isLoading,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("sign_up_button")
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text(
                                        text = "Sign Up",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (mode == AuthMode.SIGN_IN) {
                        "Don't have an account?"
                    } else {
                        "Already have an account?"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                TextButton(
                    onClick = {
                        errorMessage = null
                        infoMessage = null
                        mode = if (mode == AuthMode.SIGN_IN) AuthMode.SIGN_UP else AuthMode.SIGN_IN
                    },
                    enabled = !isLoading,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(if (mode == AuthMode.SIGN_IN) "switch_to_sign_up_button" else "switch_to_sign_in_button")
                ) {
                    Text(
                        text = if (mode == AuthMode.SIGN_IN) "Sign Up" else "Sign In",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    if (showForgotDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!resetLoading) showForgotDialog = false
            },
            title = {
                Text(
                    text = "Reset Password",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Enter your registered email address and we will send you a password reset link.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = resetEmail,
                        onValueChange = {
                            resetEmail = it
                            if (resetError != null) resetError = null
                        },
                        label = { Text("Email Address") },
                        singleLine = true,
                        enabled = !resetLoading,
                        isError = resetError != null,
                        supportingText = resetError?.let { msg -> { Text(msg) } },
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Done
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("forgot_password_email_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val email = resetEmail.trim()
                        when {
                            email.isEmpty() -> resetError = "Please enter your email address."
                            !Patterns.EMAIL_ADDRESS.matcher(email).matches() ->
                                resetError = "Please enter a valid email address."
                            else -> {
                                resetLoading = true
                                resetError = null
                                scope.launch {
                                    val result = sendPasswordReset(email)
                                    resetLoading = false
                                    result.onSuccess {
                                        showForgotDialog = false
                                        errorMessage = null
                                        infoMessage = "Password reset link sent to $email. Please check your inbox."
                                    }.onFailure { err ->
                                        resetError = err.message ?: "Failed to send reset email."
                                    }
                                }
                            }
                        }
                    },
                    enabled = !resetLoading,
                    modifier = Modifier.testTag("send_reset_link_button")
                ) {
                    if (resetLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("Send Link")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showForgotDialog = false },
                    enabled = !resetLoading,
                    modifier = Modifier.testTag("cancel_reset_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showTermsDialog) {
        AlertDialog(
            onDismissRequest = { showTermsDialog = false },
            title = { Text("Terms & Conditions") },
            text = {
                Text(
                    text = "By using Nexora IDE, your projects, conversations, and preferences are synced privately to your Firebase account. Source code generated with AI should be reviewed before production deployment. APK/AAB compilation and live shell commands require your own external Docker cloud build server.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        acceptTerms = true
                        showTermsDialog = false
                    }
                ) { Text("Accept") }
            },
            dismissButton = {
                TextButton(onClick = { showTermsDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun AuthStatusBanner(
    message: String,
    isError: Boolean
) {
    val accentColor = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accentColor.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = accentColor
            )
        }
    }
}
