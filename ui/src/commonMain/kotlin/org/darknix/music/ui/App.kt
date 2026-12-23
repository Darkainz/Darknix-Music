package org.darknix.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import org.darknix.music.lecteur.PlaybackController
import org.darknix.music.ui.resources.Res
import org.darknix.music.ui.resources.app_name
import org.darknix.music.ui.resources.tagline
import org.jetbrains.compose.resources.stringResource

/** [controller] vaut null tant que le service de lecture n'est pas joint. */
@Composable
fun App(controller: PlaybackController?) {
    Column(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(stringResource(Res.string.app_name), style = TextStyle(color = Color.White, fontSize = 32.sp))
        BasicText(stringResource(Res.string.tagline), style = TextStyle(color = Color.Gray, fontSize = 18.sp))
        if (controller != null) TestPlayer(controller)
    }
}
