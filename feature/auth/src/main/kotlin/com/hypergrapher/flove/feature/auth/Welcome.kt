package com.hypergrapher.flove.feature.auth

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.AuthRepository
import com.hypergrapher.flove.core.designsystem.BrandMark
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.GoogleGIcon
import com.hypergrapher.flove.core.designsystem.HeroBackground
import com.hypergrapher.flove.core.designsystem.PagerDots
import com.hypergrapher.flove.core.network.FloveBackendConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface GoogleProblem {
    data object NoAccount : GoogleProblem

    data object Failed : GoogleProblem

    data class Auth(
        val error: FloveError,
    ) : GoogleProblem
}

data class WelcomeState(
    val googleAvailable: Boolean = true,
    val googleLoading: Boolean = false,
    val googleProblem: GoogleProblem? = null,
)

sealed interface WelcomeEvent {
    /** The caller passes an Activity context: Credential Manager shows its picker on top of it. */
    data class GoogleClicked(
        val context: Context,
    ) : WelcomeEvent
}

@HiltViewModel
class WelcomeViewModel
    @Inject
    constructor(
        private val auth: AuthRepository,
        private val google: GoogleIdTokenProvider,
        private val config: FloveBackendConfig,
    ) : ViewModel() {
        private val _state = MutableStateFlow(WelcomeState(googleAvailable = config.googleSignInAvailable))
        val state: StateFlow<WelcomeState> = _state

        fun onEvent(event: WelcomeEvent) {
            when (event) {
                is WelcomeEvent.GoogleClicked -> signInWithGoogle(event.context)
            }
        }

        private fun signInWithGoogle(context: Context) {
            if (_state.value.googleLoading || !config.googleSignInAvailable) return
            _state.update { it.copy(googleLoading = true, googleProblem = null) }
            viewModelScope.launch {
                val problem =
                    when (val result = google.request(context, config.googleWebClientId)) {
                        is GoogleResult.Success -> {
                            when (val outcome = auth.signInWithGoogle(result.idToken, result.rawNonce)) {
                                is Outcome.Success -> null
                                is Outcome.Failure -> GoogleProblem.Auth(outcome.error)
                            }
                        }

                        GoogleResult.Cancelled -> {
                            null
                        }

                        GoogleResult.NoAccount -> {
                            GoogleProblem.NoAccount
                        }

                        GoogleResult.Failed -> {
                            GoogleProblem.Failed
                        }
                    }
                _state.update { it.copy(googleLoading = false, googleProblem = problem) }
            }
        }
    }

private const val SLIDE_COUNT = 3

@Composable
fun WelcomeScreen(
    state: WelcomeState,
    onGoogleClick: () -> Unit,
    onEmailClick: () -> Unit,
    modifier: Modifier = Modifier,
    initialSlide: Int = 0,
) {
    val spacing = FloveTheme.spacing
    val pager = rememberPagerState(initialPage = initialSlide) { SLIDE_COUNT }
    val titles =
        listOf(R.string.welcome_slide1_title, R.string.welcome_slide2_title, R.string.welcome_slide3_title)
    val bodies =
        listOf(R.string.welcome_slide1_body, R.string.welcome_slide2_body, R.string.welcome_slide3_body)
    HeroBackground(modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = spacing.s6)
                .padding(bottom = spacing.s6),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(WELCOME_TOP_WEIGHT))
            BrandMark()
            Spacer(Modifier.weight(1f))
            HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth()) { page ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(spacing.s3),
                ) {
                    Text(
                        text = stringResource(titles[page]),
                        style = FloveTheme.type.title,
                        color = FloveTheme.colors.text,
                        textAlign = TextAlign.Center,
                        minLines = 2,
                    )
                    Text(
                        text = stringResource(bodies[page]),
                        style = FloveTheme.type.body,
                        color = FloveTheme.colors.text2,
                        textAlign = TextAlign.Center,
                        minLines = 2,
                    )
                }
            }
            PagerDots(
                count = SLIDE_COUNT,
                selected = pager.currentPage,
                modifier =
                    Modifier
                        .padding(vertical = spacing.s5),
            )
            FloveButton(
                text = stringResource(R.string.welcome_continue_google),
                onClick = onGoogleClick,
                modifier = Modifier.fillMaxWidth(),
                variant = FloveButtonVariant.Light,
                size = FloveButtonSize.Large,
                leadingIcon = GoogleGIcon,
                leadingIconTint = Color.Unspecified,
                loading = state.googleLoading,
                enabled = state.googleAvailable,
            )
            GoogleNote(state)
            FloveButton(
                text = stringResource(R.string.welcome_continue_email),
                onClick = onEmailClick,
                modifier = Modifier.fillMaxWidth().padding(top = spacing.s3),
                variant = FloveButtonVariant.Tonal,
                size = FloveButtonSize.Large,
                leadingIcon = FloveIcons.Mail,
            )
            Text(
                text = stringResource(R.string.welcome_terms),
                style = FloveTheme.type.caption,
                color = FloveTheme.colors.text3,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = spacing.s4),
            )
        }
    }
}

private const val WELCOME_TOP_WEIGHT = 0.6f

@Composable
private fun GoogleNote(state: WelcomeState) {
    val problem = state.googleProblem
    val message =
        when {
            !state.googleAvailable -> R.string.welcome_google_unavailable
            problem == GoogleProblem.NoAccount -> R.string.auth_google_no_account
            problem == GoogleProblem.Failed -> R.string.auth_google_failed
            problem is GoogleProblem.Auth -> problem.error.authMessage()
            else -> null
        } ?: return
    Text(
        text = stringResource(message),
        style = FloveTheme.type.small,
        color = if (state.googleAvailable) FloveTheme.colors.error else FloveTheme.colors.text3,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = FloveTheme.spacing.s2),
    )
}

@Composable
fun WelcomeRoute(
    onEmailClick: () -> Unit,
    viewModel: WelcomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    WelcomeScreen(
        state = state,
        onGoogleClick = { viewModel.onEvent(WelcomeEvent.GoogleClicked(context)) },
        onEmailClick = onEmailClick,
    )
}
