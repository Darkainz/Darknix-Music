package org.darknix.music.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.darknix.music.ui.resources.Res
import org.darknix.music.ui.resources.licence_missing
import org.darknix.music.ui.resources.licences
import org.darknix.music.ui.resources.loading
import org.jetbrains.compose.resources.stringResource

/** Les composants livrés ; en choisir un montre sa licence. */
@Composable
internal fun LicencesScreen(state: AppState) {
    Column(Modifier.fillMaxSize()) {
        Header(state, stringResource(Res.string.licences))
        LazyColumn(Modifier.fillMaxSize(), state = state.current.list) {
            itemsIndexed(components) { index, component ->
                Pressable(
                    onClick = { state.openLicence(component) },
                    modifier = Modifier.fillMaxWidth().rememberedFocus("component:$index", isDefault = index == 0),
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Label(component.name, maxLines = 2)
                        Label(
                            listOfNotNull(component.licence.label, component.platform).joinToString(" · "),
                            style = Type.detail,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun LicenceTextScreen(
    state: AppState,
    component: Component,
) {
    Column(Modifier.fillMaxSize()) {
        Header(state, "${component.name} · ${component.licence.label}")
        val file = component.licence.file
        if (file == null) {
            Message(stringResource(Res.string.licence_missing))
            return@Column
        }
        val blocks by produceState(emptyList<String>(), file) {
            value = licenceBlocks(Res.readBytes(file).decodeToString())
        }
        if (blocks.isEmpty()) Message(stringResource(Res.string.loading))
        LazyColumn(Modifier.fillMaxSize(), state = state.current.list) {
            itemsIndexed(blocks) { index, block ->
                // Rien à activer : le focus ne sert qu'à faire défiler le texte.
                Pressable(
                    onClick = {},
                    modifier = Modifier.fillMaxWidth().rememberedFocus("block:$index", isDefault = index == 0),
                ) {
                    Label(
                        block,
                        Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        Type.detail,
                        maxLines = Int.MAX_VALUE,
                    )
                }
            }
        }
    }
}
