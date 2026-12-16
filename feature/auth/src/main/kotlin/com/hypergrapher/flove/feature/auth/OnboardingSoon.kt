package com.hypergrapher.flove.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.core.data.SessionRepository
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingSoonViewModel
    @Inject
    constructor(
        private val session: SessionRepository,
    ) : ViewModel() {
        fun signOut() {
            viewModelScope.launch { session.signOut() }
        }
    }

/** Temporary until M04 adds onboarding and pairing: signed in, with a way back out. */
@Composable
fun OnboardingSoonScreen(
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(FloveTheme.colors.bg)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.s5, vertical = spacing.s8),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.s3),
    ) {
        Text(
            text = stringResource(R.string.onboarding_soon_title),
            style = FloveTheme.type.title,
            color = FloveTheme.colors.text,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.onboarding_soon_body),
            style = FloveTheme.type.body,
            color = FloveTheme.colors.text2,
            textAlign = TextAlign.Center,
        )
        FloveButton(
            text = stringResource(R.string.auth_sign_out),
            onClick = onSignOut,
            variant = FloveButtonVariant.Tonal,
            modifier = Modifier.padding(top = spacing.s4),
        )
    }
}

@Composable
fun OnboardingSoonRoute(viewModel: OnboardingSoonViewModel = hiltViewModel()) {
    OnboardingSoonScreen(onSignOut = viewModel::signOut)
}
