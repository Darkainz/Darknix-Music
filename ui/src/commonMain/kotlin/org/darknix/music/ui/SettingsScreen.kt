package org.darknix.music.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.darknix.music.domaine.APP_AUTHOR
import org.darknix.music.domaine.APP_VERSION
import org.darknix.music.domaine.PROJECT_URL
import org.darknix.music.source.StreamQuality
import org.darknix.music.ui.resources.Res
import org.darknix.music.ui.resources.about
import org.darknix.music.ui.resources.about_author
import org.darknix.music.ui.resources.about_licence
import org.darknix.music.ui.resources.about_source
import org.darknix.music.ui.resources.about_unofficial
import org.darknix.music.ui.resources.about_version
import org.darknix.music.ui.resources.app_name
import org.darknix.music.ui.resources.audio_quality
import org.darknix.music.ui.resources.language
import org.darknix.music.ui.resources.language_english
import org.darknix.music.ui.resources.language_french
import org.darknix.music.ui.resources.language_system
import org.darknix.music.ui.resources.licences
import org.darknix.music.ui.resources.quality_data_saver
import org.darknix.music.ui.resources.quality_high
import org.darknix.music.ui.resources.quality_next_load
import org.darknix.music.ui.resources.settings
import org.darknix.music.ui.resources.update_available
import org.darknix.music.ui.resources.updates
import org.darknix.music.ui.resources.updates_note
import org.darknix.music.ui.resources.updates_off
import org.darknix.music.ui.resources.updates_on
import org.jetbrains.compose.resources.stringResource

/** Ce qui ne prend pas le focus reste au-dessus d'un bouton : à la télécommande, tout peut être vu. */
@Composable
internal fun SettingsScreen(state: AppState) {
    Column(Modifier.fillMaxSize()) {
        Header(state, stringResource(Res.string.settings))
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LanguageChoice(state.preferences)
            QualityChoice(state.preferences)
            UpdateChoice(state)
            Label(stringResource(Res.string.about), style = Type.heading)
            Label(stringResource(Res.string.app_name))
            Label(stringResource(Res.string.about_version, APP_VERSION), style = Type.detail)
            Label(stringResource(Res.string.about_author, APP_AUTHOR), style = Type.detail)
            Label(stringResource(Res.string.about_licence), style = Type.detail)
            Label(stringResource(Res.string.about_source), style = Type.detail)
            // En clair : la télé n'a pas forcément de navigateur.
            Label(PROJECT_URL, maxLines = 3)
            Label(stringResource(Res.string.about_unofficial), style = Type.detail, maxLines = 6)
            Button(
                stringResource(Res.string.licences),
                state::openLicences,
                Modifier.rememberedFocus("licences").endOfRow(),
            )
        }
    }
}

/**
 * Au bout d'une ligne, Droite ne fait rien : sans cela, le curseur saute au bouton le plus à droite d'une
 * autre ligne.
 */
private fun Modifier.endOfRow(isLast: Boolean = true): Modifier =
    if (isLast) focusProperties { right = FocusRequester.Cancel } else this

/** La langue en cours prend le focus à l'ouverture de l'écran. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguageChoice(preferences: Preferences) {
    Label(stringResource(Res.string.language), style = Type.heading)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AppLanguage.entries.forEach { language ->
            val name =
                when (language) {
                    AppLanguage.SYSTEM -> Res.string.language_system
                    AppLanguage.ENGLISH -> Res.string.language_english
                    AppLanguage.FRENCH -> Res.string.language_french
                }
            val selected = language == preferences.language
            Button(
                stringResource(name),
                { preferences.chooseLanguage(language) },
                Modifier
                    .rememberedFocus("language:${language.name}", isDefault = selected)
                    .endOfRow(language == AppLanguage.entries.last()),
                selected = selected,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QualityChoice(preferences: Preferences) {
    Label(stringResource(Res.string.audio_quality), style = Type.heading)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StreamQuality.entries.forEach { quality ->
            val name =
                when (quality) {
                    StreamQuality.HIGH -> Res.string.quality_high
                    StreamQuality.LOW -> Res.string.quality_data_saver
                }
            Button(
                stringResource(name),
                { preferences.chooseQuality(quality) },
                Modifier
                    .rememberedFocus("quality:${quality.name}")
                    .endOfRow(quality == StreamQuality.entries.last()),
                selected = quality == preferences.quality,
            )
        }
    }
    Label(stringResource(Res.string.quality_next_load), style = Type.detail, maxLines = 3)
}

/** L'avis, s'il y en a un, reste au-dessus des deux boutons : à la télécommande, il peut être vu. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UpdateChoice(state: AppState) {
    Label(stringResource(Res.string.updates), style = Type.heading)
    NewVersionNotice(state.updates)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(true, false).forEach { enabled ->
            Button(
                stringResource(if (enabled) Res.string.updates_on else Res.string.updates_off),
                { state.updates.enable(enabled) },
                Modifier.rememberedFocus("updates:$enabled").endOfRow(!enabled),
                selected = enabled == state.preferences.checkForUpdates,
            )
        }
    }
    Label(stringResource(Res.string.updates_note), style = Type.detail, maxLines = 4)
}

/** Seulement l'adresse : rien n'est téléchargé ni ouvert. Ne prend pas le focus. */
@Composable
internal fun NewVersionNotice(
    updates: UpdateCheck,
    modifier: Modifier = Modifier,
    align: TextAlign = TextAlign.Start,
) {
    val version = updates.newVersion ?: return
    Label(
        stringResource(Res.string.update_available, version) + "\n" + LATEST_RELEASE_URL,
        modifier,
        color = Palette.accent,
        maxLines = 6,
        align = align,
    )
}
