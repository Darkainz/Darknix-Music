package org.darknix.music.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.darknix.music.ui.resources.Res
import org.darknix.music.ui.resources.app_name
import org.darknix.music.ui.resources.loading
import org.darknix.music.ui.resources.phone_if_scan_fails
import org.darknix.music.ui.resources.phone_no_network
import org.darknix.music.ui.resources.phone_page_label
import org.darknix.music.ui.resources.phone_page_language
import org.darknix.music.ui.resources.phone_page_refused
import org.darknix.music.ui.resources.phone_page_send
import org.darknix.music.ui.resources.phone_page_sent
import org.darknix.music.ui.resources.phone_same_network
import org.darknix.music.ui.resources.phone_scan
import org.darknix.music.ui.resources.search
import org.jetbrains.compose.resources.stringResource
import kotlin.math.floor

/** La recherche sur la télé : le champ (clavier à l'écran) et, à côté, la saisie depuis un téléphone. */
@Composable
internal fun TvSearchScreen(state: AppState) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Label(stringResource(Res.string.search), style = Type.title)
            SearchBar(state, isDefaultFocus = true)
            NewVersionNotice(state.updates)
        }
        if (state.phone.isAvailable) PhoneColumn(state.phone, Modifier.width(240.dp))
    }
}

/** Visible, elle ouvre la page ; retirée de l'écran, elle la ferme. */
@Composable
private fun PhoneColumn(
    phone: PhoneEntry,
    modifier: Modifier,
) {
    val texts =
        PhoneTexts(
            language = stringResource(Res.string.phone_page_language),
            title = stringResource(Res.string.app_name),
            label = stringResource(Res.string.phone_page_label),
            send = stringResource(Res.string.phone_page_send),
            sent = stringResource(Res.string.phone_page_sent),
            refused = stringResource(Res.string.phone_page_refused),
        )
    DisposableEffect(phone, texts) {
        phone.show(texts)
        onDispose { phone.hide() }
    }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (val panel = phone.panel) {
            PhonePanel.Opening -> Note(stringResource(Res.string.loading))
            PhonePanel.NoNetwork -> Note(stringResource(Res.string.phone_no_network))
            is PhonePanel.Open -> {
                Note(stringResource(Res.string.phone_scan))
                QrCodeImage(panel.session, Modifier.size(200.dp))
                Label(
                    stringResource(Res.string.phone_if_scan_fails) + "\n" + panel.session.address,
                    Modifier.fillMaxWidth(),
                    Type.detail,
                    maxLines = 4,
                    align = TextAlign.Center,
                )
                Note(stringResource(Res.string.phone_same_network))
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Label(text, Modifier.fillMaxWidth(), Type.detail, maxLines = 3, align = TextAlign.Center)
}

/** Noir sur blanc avec sa marge, en pixels entiers : les modules restent nets pour l'appareil photo. */
@Composable
private fun QrCodeImage(
    session: PhoneSession,
    modifier: Modifier,
) {
    Canvas(modifier) {
        val modules = session.qrSize + 2 * QUIET_ZONE
        val module = floor(size.minDimension / modules)
        val side = module * modules
        val corner = Offset(floor((size.width - side) / 2), floor((size.height - side) / 2))
        drawRect(Color.White, corner, Size(side, side))
        for (y in 0 until session.qrSize) {
            for (x in 0 until session.qrSize) {
                if (session.isDark(x, y)) {
                    val offset = Offset((x + QUIET_ZONE) * module, (y + QUIET_ZONE) * module)
                    drawRect(Color.Black, corner + offset, Size(module, module))
                }
            }
        }
    }
}

/** Largeur de la marge blanche, en modules. */
private const val QUIET_ZONE = 4
