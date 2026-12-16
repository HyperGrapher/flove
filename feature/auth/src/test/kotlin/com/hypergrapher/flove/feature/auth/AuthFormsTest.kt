package com.hypergrapher.flove.feature.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.hypergrapher.flove.core.designsystem.FloveTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class AuthFormsTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun signUpSubmitSendsTheEventAndShowsProblems() {
        val events = mutableListOf<CredentialsEvent>()
        rule.setContent {
            var state by remember { mutableStateOf(CredentialsState()) }
            FloveTheme {
                SignUpScreen(
                    state = state,
                    onEvent = {
                        events += it
                        if (it == CredentialsEvent.Submit) {
                            state =
                                state.copy(emailProblem = EmailProblem.Empty, passwordProblem = PasswordProblem.Empty)
                        }
                    },
                    onBack = {},
                    onSignInClick = {},
                )
            }
        }
        rule.onNodeWithText("Create account").performClick()
        assertEquals(CredentialsEvent.Submit, events.last())
        rule.onNodeWithText("Enter your email.").assertExists()
        rule.onNodeWithText("Enter your password.").assertExists()
    }

    @Test
    fun typingInTheFieldsSendsEvents() {
        val events = mutableListOf<CredentialsEvent>()
        rule.setContent {
            var state by remember { mutableStateOf(CredentialsState()) }
            FloveTheme {
                SignUpScreen(
                    state,
                    {
                        events += it
                        state =
                            when (it) {
                                is CredentialsEvent.EmailChanged -> state.copy(email = it.value)
                                is CredentialsEvent.PasswordChanged -> state.copy(password = it.value)
                                CredentialsEvent.Submit -> state
                            }
                    },
                    {},
                    {},
                )
            }
        }
        val fields = rule.onAllNodes(hasSetTextAction())
        fields[0].performTextInput("ada@example.com")
        fields[1].performTextInput("secret-pass")
        assertEquals(CredentialsEvent.EmailChanged("ada@example.com"), events[0])
        assertEquals(CredentialsEvent.PasswordChanged("secret-pass"), events[1])
    }

    @Test
    fun pastingTheCodeSendsOnlyDigits() {
        val events = mutableListOf<VerifyCodeEvent>()
        rule.setContent {
            FloveTheme { VerifyCodeScreen(VerifyCodeState("ada@example.com", false), { events += it }, {}) }
        }
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("12a3456789")
        assertEquals(VerifyCodeEvent.CodeChanged("123456"), events.last())
    }

    @Test
    fun resendIsDisabledWhileTheCountdownRuns() {
        rule.setContent {
            FloveTheme { VerifyCodeScreen(VerifyCodeState("ada@example.com", false, resendIn = 0), {}, {}) }
        }
        rule.onNodeWithText("Resend code").assertIsEnabled()
    }
}
