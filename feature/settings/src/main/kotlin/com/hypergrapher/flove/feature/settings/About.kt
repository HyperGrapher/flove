package com.hypergrapher.flove.feature.settings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hypergrapher.flove.core.designsystem.EmptyState
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SectionHeader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The privacy policy and the terms are written in M23; until then this page says so. */
@Composable
fun LegalScreen(onBack: () -> Unit) {
    SettingsPage(stringResource(R.string.legal_title), onBack) {
        EmptyState(
            title = stringResource(R.string.legal_heading),
            body = stringResource(R.string.legal_body),
            image = { SceneArt(Scene.Envelope, size = FloveTheme.sizes.sceneEmpty) },
        )
    }
}

/** The list that `./gradlew :app:updateLicences` writes from the libraries in the app (D-259). */
@Serializable
data class Licences(
    val groups: List<LicenceGroup>,
)

private const val MAP_CREDIT_URL = "https://www.openstreetmap.org/copyright"

/** Libraries under one licence. [text] names a file in res/raw with the whole text, [url] is where it is online. */
@Serializable
data class LicenceGroup(
    val name: String,
    val url: String = "",
    val text: String = "",
    val libraries: List<String>,
)

@Composable
fun LicencesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var licences by remember { mutableStateOf<Licences?>(null) }
    LaunchedEffect(Unit) { licences = withContext(Dispatchers.IO) { readLicences(context) } }
    LicencesContent(licences, onBack)
}

internal fun readLicences(context: Context): Licences =
    Json.decodeFromString(
        context.resources
            .openRawResource(R.raw.licences)
            .bufferedReader()
            .use { it.readText() },
    )

@Composable
fun LicencesContent(
    licences: Licences?,
    onBack: () -> Unit,
) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    SettingsPage(stringResource(R.string.licences_title), onBack) {
        Text(
            stringResource(R.string.licences_body),
            style = FloveTheme.type.body,
            color = FloveTheme.colors.text2,
        )
        // the picture on Home's map card has no room for the credit the licence asks for
        SectionHeader(stringResource(R.string.licences_map))
        ListGroup {
            ListRow(
                title = stringResource(R.string.licences_map_credit),
                onClick = { openWebPage(context, MAP_CREDIT_URL) },
                divider = false,
            )
        }
        licences?.groups?.forEach { group ->
            SectionHeader(group.name)
            ListGroup {
                ListRow(
                    title = stringResource(R.string.licences_read),
                    onClick = {
                        if (group.text.isNotEmpty()) {
                            open = group.text
                        } else {
                            openWebPage(context, group.url)
                        }
                    },
                )
                group.libraries.forEachIndexed { index, library ->
                    ListRow(title = library, divider = index < group.libraries.lastIndex)
                }
            }
        }
    }
    open?.let { name -> LicenceSheet(name) { open = null } }
}

@Composable
private fun LicenceSheet(
    name: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var text by remember(name) { mutableStateOf("") }
    LaunchedEffect(name) { text = withContext(Dispatchers.IO) { readText(context, name) } }
    val height =
        with(LocalDensity.current) {
            LocalWindowInfo.current.containerSize.height
                .toDp()
        }
    FloveBottomSheet(onDismiss = onDismiss) {
        Text(
            text,
            Modifier.fillMaxWidth().heightIn(max = height * SHEET_SHARE).verticalScroll(rememberScrollState()),
            style = FloveTheme.type.small,
            color = FloveTheme.colors.text2,
        )
    }
}

private fun readText(
    context: Context,
    name: String,
): String {
    val id =
        when (name) {
            "licence_apache_2" -> R.raw.licence_apache_2
            "licence_slf4j" -> R.raw.licence_slf4j
            "licence_supabase" -> R.raw.licence_supabase
            "licence_protobuf" -> R.raw.licence_protobuf
            "licence_lucide" -> R.raw.licence_lucide
            "licence_plus_jakarta_sans" -> R.raw.licence_plus_jakarta_sans
            else -> return ""
        }
    return context.resources
        .openRawResource(id)
        .bufferedReader()
        .use { it.readText() }
}

private fun openWebPage(
    context: Context,
    url: String,
) {
    val view = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
    // a phone without a browser: nothing to open it with
    runCatching { context.startActivity(view) }
}

private const val SHEET_SHARE = 0.7f
