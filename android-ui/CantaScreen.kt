package __PACKAGE__

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** 9.0 · El apartado de Karaoke. */
@Composable
fun CantaScreen() { val sk = rememberSkin(); Box(Modifier.fillMaxSize().padding(20.dp)) { Titular("Karaoke", sk, tam = 25f) } }
