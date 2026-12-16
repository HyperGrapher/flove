package com.hypergrapher.flove.feature.auth

import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.captureScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class AuthScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private val none: (Any) -> Unit = {}
    private val filled = CredentialsState(email = "ada@example.com", password = "correct-horse")

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        fontScale: Float = 1f,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) = rule.captureScreen(name, device, locale, fontScale, content)

    // Welcome
    @Test fun welcome_modern_en() =
        shoot("Welcome", FloveDevice.Modern, FloveLocale.En) {
            WelcomeScreen(WelcomeState(), {}, {})
        }

    @Test fun welcome_small_de() =
        shoot("Welcome", FloveDevice.Small, FloveLocale.De) {
            WelcomeScreen(WelcomeState(), {}, {})
        }

    @Test fun welcome_small_en_fs130() =
        shoot("Welcome", FloveDevice.Small, FloveLocale.En, 1.3f) {
            WelcomeScreen(WelcomeState(), {}, {})
        }

    @Test fun welcomeNoGoogle_small_de() =
        shoot("WelcomeNoGoogle", FloveDevice.Small, FloveLocale.De) {
            WelcomeScreen(WelcomeState(googleAvailable = false), {}, {})
        }

    // Sign up
    @Test fun signUp_modern_en() =
        shoot("SignUp", FloveDevice.Modern, FloveLocale.En) {
            SignUpScreen(filled, none, {}, {})
        }

    @Test fun signUp_small_de() =
        shoot(
            "SignUp",
            FloveDevice.Small,
            FloveLocale.De,
        ) { SignUpScreen(filled, none, {}, {}) }

    @Test fun signUpProblems_modern_en() =
        shoot("SignUpProblems", FloveDevice.Modern, FloveLocale.En) {
            SignUpScreen(
                CredentialsState("ada@", "short", EmailProblem.Invalid, PasswordProblem.TooShort),
                none,
                {},
                {},
            )
        }

    @Test fun signUpError_small_de() =
        shoot("SignUpError", FloveDevice.Small, FloveLocale.De) {
            SignUpScreen(filled.copy(error = FloveError.EmailInUse), none, {}, {})
        }

    // Sign in
    @Test fun signIn_modern_en() =
        shoot("SignIn", FloveDevice.Modern, FloveLocale.En) {
            SignInScreen(filled, none, {}, {}, {})
        }

    @Test fun signIn_small_de() =
        shoot("SignIn", FloveDevice.Small, FloveLocale.De) {
            SignInScreen(filled, none, {}, {}, {})
        }

    @Test fun signInError_modern_en() =
        shoot("SignInError", FloveDevice.Modern, FloveLocale.En) {
            SignInScreen(filled.copy(error = FloveError.InvalidCredentials), none, {}, {}, {})
        }

    @Test fun signInError_small_de() =
        shoot("SignInError", FloveDevice.Small, FloveLocale.De) {
            SignInScreen(filled.copy(error = FloveError.InvalidCredentials), none, {}, {}, {})
        }

    // Verify code
    private val verify = VerifyCodeState("ada@example.com", recovery = false, code = "123", resendIn = 38)

    @Test fun verifyCode_modern_en() =
        shoot("VerifyCode", FloveDevice.Modern, FloveLocale.En) {
            VerifyCodeScreen(verify, none, {})
        }

    @Test fun verifyCode_small_de() =
        shoot("VerifyCode", FloveDevice.Small, FloveLocale.De) {
            VerifyCodeScreen(verify, none, {})
        }

    @Test fun verifyCodeError_small_de() =
        shoot("VerifyCodeError", FloveDevice.Small, FloveLocale.De) {
            VerifyCodeScreen(verify.copy(code = "", error = FloveError.CodeInvalid, resendIn = 0), none, {})
        }

    // Forgot password
    private val forgot = ForgotPasswordState(email = "ada@example.com")

    @Test fun forgotPassword_modern_en() =
        shoot("ForgotPassword", FloveDevice.Modern, FloveLocale.En) { ForgotPasswordScreen(forgot, none, {}) }

    @Test fun forgotPassword_small_de() =
        shoot("ForgotPassword", FloveDevice.Small, FloveLocale.De) { ForgotPasswordScreen(forgot, none, {}) }

    @Test fun forgotPasswordError_modern_en() =
        shoot("ForgotPasswordError", FloveDevice.Modern, FloveLocale.En) {
            ForgotPasswordScreen(ForgotPasswordState("x", EmailProblem.Invalid), none, {})
        }

    // New password
    @Test fun newPassword_modern_en() =
        shoot("NewPassword", FloveDevice.Modern, FloveLocale.En) {
            NewPasswordScreen(NewPasswordState(password = "new-password"), none, {})
        }

    @Test fun newPassword_small_de() =
        shoot("NewPassword", FloveDevice.Small, FloveLocale.De) {
            NewPasswordScreen(NewPasswordState(password = "new-password"), none, {})
        }

    @Test fun newPasswordError_small_de() =
        shoot("NewPasswordError", FloveDevice.Small, FloveLocale.De) {
            NewPasswordScreen(NewPasswordState(password = "kurz", problem = PasswordProblem.TooShort), none, {})
        }

    // Placeholder after sign-in
    @Test fun onboardingSoon_modern_en() =
        shoot("OnboardingSoon", FloveDevice.Modern, FloveLocale.En) {
            OnboardingSoonScreen({})
        }

    @Test fun onboardingSoon_small_de() =
        shoot("OnboardingSoon", FloveDevice.Small, FloveLocale.De) {
            OnboardingSoonScreen({})
        }
}
