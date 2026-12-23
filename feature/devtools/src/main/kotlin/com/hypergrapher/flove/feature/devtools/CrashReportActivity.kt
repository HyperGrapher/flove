package com.hypergrapher.flove.feature.devtools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar

/** Dev builds only: the last crash, to copy or share; closing it deletes it from the phone. */
class CrashReportActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val report = runCatching { CrashCatcher.file(this).readText() }.getOrNull()
        if (report == null) {
            finish()
            return
        }
        setContent {
            FloveTheme {
                CrashReportContent(
                    report = report,
                    onCopy = { copy(report) },
                    onShare = { share(report) },
                    onClose = {
                        CrashCatcher.file(this).delete()
                        finish()
                    },
                )
            }
        }
    }

    private fun copy(report: String) {
        getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText(getString(R.string.crash_title), report))
        Toast.makeText(this, R.string.crash_copied, Toast.LENGTH_SHORT).show()
    }

    private fun share(report: String) {
        val send =
            Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.crash_title))
                .putExtra(Intent.EXTRA_TEXT, report)
        startActivity(Intent.createChooser(send, getString(R.string.crash_share)))
    }
}

/** The report screen without its activity, for the screenshot test. */
@Composable
fun CrashReportContent(
    report: String,
    onCopy: () -> Unit = {},
    onShare: () -> Unit = {},
    onClose: () -> Unit = {},
) {
    val spacing = FloveTheme.spacing
    Column(
        Modifier
            .fillMaxSize()
            .background(FloveTheme.colors.bg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        FloveTopBar(title = stringResource(R.string.crash_title), onBack = onClose)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.screen, vertical = spacing.s3),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            Text(stringResource(R.string.crash_intro), style = FloveTheme.type.body, color = FloveTheme.colors.text2)
            FloveCard(Modifier.fillMaxWidth()) {
                SelectionContainer {
                    Text(report, style = FloveTheme.type.small, color = FloveTheme.colors.text)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = spacing.screen, vertical = spacing.s3),
            horizontalArrangement = Arrangement.spacedBy(spacing.s2),
        ) {
            FloveButton(stringResource(R.string.crash_copy), onCopy, Modifier.weight(1f), FloveButtonVariant.Tonal)
            FloveButton(stringResource(R.string.crash_share), onShare, Modifier.weight(1f))
        }
    }
}
