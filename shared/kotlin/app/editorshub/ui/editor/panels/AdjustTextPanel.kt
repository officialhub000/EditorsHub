package app.editorshub.ui.editor.panels

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.editorshub.R
import app.editorshub.editor.EditorState
import app.editorshub.editor.KeyTarget
import app.editorshub.effects.EffectParam
import app.editorshub.engine.FONT_WEIGHT_EFFECT
import app.editorshub.fonts.FontAxis
import app.editorshub.fonts.FontChoices
import app.editorshub.fonts.FontLibrary
import app.editorshub.fonts.FontName
import app.editorshub.model.Layer
import app.editorshub.model.PropRef
import app.editorshub.model.effects
import app.editorshub.model.font
import app.editorshub.model.fontAxes
import app.editorshub.model.fontAxisRef
import app.editorshub.model.formatFloats
import app.editorshub.model.textWeight
import app.editorshub.model.withEffect
import app.editorshub.model.withEffectProperty
import app.editorshub.model.withFontAxis
import app.editorshub.ui.editor.axisLabel
import app.editorshub.ui.editor.deskVerticalScroll
import app.editorshub.ui.theme.Am
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class AxisSpot(val axis: FontAxis, val ref: PropRef, val value: Float, val effect: Int)

internal fun Layer.axisSpot(axis: FontAxis): AxisSpot {
    if (axis.tag != "wght") return AxisSpot(axis, fontAxisRef(axis.tag), fontAxes[axis.tag] ?: axis.default, -1)
    val effect = effects.indexOfLast { it["id"] == FONT_WEIGHT_EFFECT && it["hidden"] != "true" }
    val name = FontName.parse(font)
    val weight = textWeight ?: if (name.source == "imported") axis.default else name.weight.toFloat()
    return AxisSpot(axis, if (effect >= 0) PropRef.effect(effect, "weight") else fontAxisRef("wght"), weight, effect)
}

internal fun axisParam(axis: FontAxis, label: String): EffectParam {
    val min = if (axis.tag == "wght") axis.min.coerceAtLeast(1f) else axis.min
    val max = if (axis.tag == "wght") axis.max.coerceAtMost(1000f) else axis.max
    return EffectParam(axis.tag, label, "float", "${axis.default}", min, max, if (max - min < 20f) 0.1f else 1f)
}

internal fun Layer.withAxis(spot: AxisSpot, value: Float): Layer =
    if (spot.effect >= 0) withEffect(spot.effect) { it.withEffectProperty("weight", "float", formatFloats(floatArrayOf(value)), t, snap) } else withFontAxis(spot.axis.tag, value)

@Composable
internal fun AdjustTextPanel(state: EditorState, layer: Layer, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val library = remember { state.engine.fonts ?: FontLibrary(context) }
    val downloads by library.revision.collectAsState()
    val choices by produceState<FontChoices?>(null, layer.font, downloads) { value = withContext(Dispatchers.IO) { library.choices(layer.font) } }
    val spots = choices?.axes?.sortedBy { it.tag != "wght" }?.map(layer::axisSpot)
    val chosen = spots?.firstOrNull { it.ref == state.textAxis?.ref } ?: spots?.firstOrNull()
    val target = chosen?.let { KeyTarget(it.ref, formatFloats(floatArrayOf(it.value))) }
    LaunchedEffect(target, choices) { if (choices != null) state.textAxis = target }
    if (spots == null) return
    if (spots.isEmpty()) {
        Box(modifier.padding(horizontal = 24.dp), Alignment.Center) { Text(stringResource(R.string.adjust_text_none), color = Am.OnDarkDim, fontSize = 14.sp, textAlign = TextAlign.Center) }
        return
    }
    Column(modifier.deskVerticalScroll()) {
        for (spot in spots) {
            val label = if (spot.axis.tag == "wght") stringResource(R.string.font_weight) else axisLabel(spot.axis)
            val param = axisParam(spot.axis, label)
            val min = param.min
            val max = param.max
            EffectNumbers(state, param, "${spot.value.coerceIn(min, max)}", true, spot.ref == chosen?.ref, { state.textAxis = KeyTarget(spot.ref, formatFloats(floatArrayOf(spot.value))) },
                layer.keyframes(spot.ref).isNotEmpty()) { text, gesture ->
                val value = text.toFloatOrNull() ?: return@EffectNumbers
                state.editSelected(if (gesture) "font-axis-${spot.axis.tag}" else null) { it.withAxis(spot, value.coerceIn(min, max)) }
            }
        }
    }
}
