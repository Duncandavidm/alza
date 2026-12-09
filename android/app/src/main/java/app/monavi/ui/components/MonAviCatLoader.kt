package app.monavi.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.monavi.R
import app.monavi.ui.theme.IosMotion
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.rememberReduceMotion
import app.monavi.ui.theme.weight

/** Los 48 cuadros del gato (MonAviCat00...47 de iOS) en `res/drawable-nodpi`. */
private val catFrames = intArrayOf(
    R.drawable.monavi_cat_00, R.drawable.monavi_cat_01, R.drawable.monavi_cat_02, R.drawable.monavi_cat_03,
    R.drawable.monavi_cat_04, R.drawable.monavi_cat_05, R.drawable.monavi_cat_06, R.drawable.monavi_cat_07,
    R.drawable.monavi_cat_08, R.drawable.monavi_cat_09, R.drawable.monavi_cat_10, R.drawable.monavi_cat_11,
    R.drawable.monavi_cat_12, R.drawable.monavi_cat_13, R.drawable.monavi_cat_14, R.drawable.monavi_cat_15,
    R.drawable.monavi_cat_16, R.drawable.monavi_cat_17, R.drawable.monavi_cat_18, R.drawable.monavi_cat_19,
    R.drawable.monavi_cat_20, R.drawable.monavi_cat_21, R.drawable.monavi_cat_22, R.drawable.monavi_cat_23,
    R.drawable.monavi_cat_24, R.drawable.monavi_cat_25, R.drawable.monavi_cat_26, R.drawable.monavi_cat_27,
    R.drawable.monavi_cat_28, R.drawable.monavi_cat_29, R.drawable.monavi_cat_30, R.drawable.monavi_cat_31,
    R.drawable.monavi_cat_32, R.drawable.monavi_cat_33, R.drawable.monavi_cat_34, R.drawable.monavi_cat_35,
    R.drawable.monavi_cat_36, R.drawable.monavi_cat_37, R.drawable.monavi_cat_38, R.drawable.monavi_cat_39,
    R.drawable.monavi_cat_40, R.drawable.monavi_cat_41, R.drawable.monavi_cat_42, R.drawable.monavi_cat_43,
    R.drawable.monavi_cat_44, R.drawable.monavi_cat_45, R.drawable.monavi_cat_46, R.drawable.monavi_cat_47,
)

/**
 * Espera con personalidad (Core/Microinteractions.swift `MonAviCatLoader`): el gato verde de
 * MonAvi jugando con una bola de lana, a 24 cuadros por segundo, con el mensaje debajo.
 * Con Reducir movimiento se queda en el cuadro 10.
 */
@Composable
fun MonAviCatLoader(
    message: String,
    modifier: Modifier = Modifier,
    size: Dp = 240.dp,
) {
    val reduceMotion = rememberReduceMotion()
    val time by rememberFrameTime(absolute = true, running = !reduceMotion)
    val index = if (reduceMotion) 10 else ((time * 24).toLong() % catFrames.size).toInt()
    Column(
        modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = message },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Image(
            painterResource(catFrames[index]),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size, size * 0.75f),
        )
        Crossfade(message, animationSpec = IosMotion.easeInOut(), label = "catMessage") { text ->
            Text(
                text,
                style = MonAviTheme.type.subheadline.weight(FontWeight.SemiBold),
                color = MonAviTheme.colors.secondaryLabel,
                textAlign = TextAlign.Center,
            )
        }
    }
}
