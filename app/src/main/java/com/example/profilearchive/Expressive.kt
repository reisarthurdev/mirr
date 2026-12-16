package com.example.profilearchive

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.MutableState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Componentes no estilo Material 3 Expressive, feitos à mão: a versão do Material 3 do app (1.3)
// ainda não tem os expressivos, e as versões que têm são experimentais e mudam de API a cada release.

/** Mola com um pouco de quique, a "assinatura" do Expressive para forma e posição. */
private fun <T> bouncy() = spring<T>(dampingRatio = 0.6f, stiffness = 800f)

/**
 * "Apertado" que dura pelo menos [minMs]: num toque rápido o press e o release chegam quase no mesmo
 * frame e a mudança de forma nem aparecia.
 */
@Composable
private fun MutableInteractionSource.pressedAtLeast(minMs: Long = 150): State<Boolean> {
    val s = remember { mutableStateOf(false) }
    LaunchedEffect(this) {
        val scope = this
        var at = 0L
        var job: Job? = null
        interactions.collect { i ->
            when (i) {
                is PressInteraction.Press -> { job?.cancel(); at = SystemClock.uptimeMillis(); s.value = true }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    val wait = minMs - (SystemClock.uptimeMillis() - at)
                    job = scope.launch { if (wait > 0) delay(wait); s.value = false }
                }
            }
        }
    }
    return s
}

private fun corners(start: Dp, end: Dp) = RoundedCornerShape(start, end, end, start)

enum class BtnStyle { Filled, Tonal, Outlined }

/** Botão em pílula que vira retângulo de cantos arredondados enquanto está apertado e volta com quique. */
@Composable
fun ExpressiveButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 52.dp,
    style: BtnStyle = BtnStyle.Filled,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.pressedAtLeast()
    val r by animateDpAsState(if (pressed) 12.dp else height / 2, bouncy(), label = "r")
    BtnSurface(onClick, modifier, RoundedCornerShape(r), style, selected = false, enabled, src, content)
}

@Composable
private fun BtnSurface(
    onClick: () -> Unit, modifier: Modifier, shape: RoundedCornerShape, style: BtnStyle, selected: Boolean,
    enabled: Boolean, src: MutableInteractionSource, content: @Composable RowScope.() -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val (bg, fg) = when {
        !enabled -> (if (style == BtnStyle.Outlined) Color.Transparent else c.onSurface.copy(alpha = .12f)) to c.onSurface.copy(alpha = .38f)
        selected || style == BtnStyle.Filled -> c.primary to c.onPrimary
        style == BtnStyle.Tonal -> c.secondaryContainer to c.onSecondaryContainer
        else -> Color.Transparent to c.onSurfaceVariant
    }
    val bgA by animateColorAsState(bg, tween(180), label = "bg")
    val fgA by animateColorAsState(fg, tween(180), label = "fg")
    Surface(
        onClick = onClick, modifier = modifier, enabled = enabled, shape = shape, color = bgA, contentColor = fgA,
        border = if (style == BtnStyle.Outlined && !selected) BorderStroke(1.dp, if (enabled) c.outlineVariant else c.onSurface.copy(alpha = .12f)) else null,
        interactionSource = src,
    ) {
        ProvideTextStyle(MaterialTheme.typography.labelLarge) {
            Row(Modifier.padding(PaddingValues(horizontal = 16.dp)), horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically, content = content)
        }
    }
}

/**
 * Grupo de botões conectados (Expressive): pílulas encostadas com cantos internos pequenos. O apertado
 * engorda um pouco e afina os cantos; o selecionado vira pílula inteira.
 */
class ButtonGroupScope internal constructor(val rowScope: RowScope, val count: Int, val height: Dp)

@Composable
fun ButtonGroup(modifier: Modifier = Modifier, count: Int, height: Dp = 52.dp, content: @Composable ButtonGroupScope.() -> Unit) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp)) { ButtonGroupScope(this, count, height).content() }
}

@Composable
fun ButtonGroupScope.GroupButton(
    onClick: () -> Unit,
    index: Int,
    style: BtnStyle = BtnStyle.Filled,
    selected: Boolean = false,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.pressedAtLeast()
    val full = height / 2
    val inner = when { pressed -> 4.dp; selected -> full; else -> 8.dp }
    val outer = if (pressed) 12.dp else full
    val start by animateDpAsState(if (index == 0) outer else inner, bouncy(), label = "s")
    val end by animateDpAsState(if (index == count - 1) outer else inner, bouncy(), label = "e")
    val w by animateFloatAsState(if (pressed) 1.15f else 1f, bouncy(), label = "w")
    with(rowScope) {
        BtnSurface(onClick, Modifier.weight(w).height(height), corners(start, end), style, selected, enabled, src, content)
    }
}

/**
 * Seletor de opções conectadas com uma pílula que DESLIZA até a opção escolhida (com quique), em vez de
 * cada botão trocar de cor em fade. A cor do texto acompanha a posição da pílula.
 */
@Composable
fun SlidingSelector(
    labels: List<String>, selected: Int, modifier: Modifier = Modifier, height: Dp = 52.dp,
    bounds: MutableState<List<RoundRect>>? = null, onSelect: (Int) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val n = labels.size
    val gap = 2.dp
    val full = height / 2
    val pos by animateFloatAsState(selected.toFloat(), spring(dampingRatio = 0.7f, stiffness = 500f), label = "pos")
    val density = LocalDensity.current
    BoxWithConstraints(
        modifier.fillMaxWidth().height(height)
            // só os segmentos (com os cantos certos), não os espacinhos entre eles: o espacinho é o fundo
            // do card e tem que fazer o fade junto com o resto da tela
            .then(if (bounds == null) Modifier else Modifier.onGloballyPositioned { lc ->
                val r = lc.boundsInRoot()
                val g = with(density) { gap.toPx() }; val sw = (r.width - g * (n - 1)) / n
                val fullR = CornerRadius(r.height / 2); val innerR = CornerRadius(with(density) { 8.dp.toPx() })
                bounds.value = List(n) { i ->
                    val l = r.left + i * (sw + g)
                    val s = if (i == 0) fullR else innerR
                    val e = if (i == n - 1) fullR else innerR
                    RoundRect(l, r.top, l + sw, r.bottom, s, e, e, s)
                }
            })
    ) {
        val segW = (maxWidth - gap * (n - 1)) / n
        val sources = remember(n) { List(n) { MutableInteractionSource() } }
        // fundo: segmentos encostados (cantos internos pequenos)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            for (i in 0 until n) {
                Box(Modifier.weight(1f).fillMaxHeight()
                    .background(c.secondaryContainer, corners(if (i == 0) full else 8.dp, if (i == n - 1) full else 8.dp)))
            }
        }
        // pílula deslizante com a MESMA forma do segmento embaixo (canto de fora redondo, de dentro 8 dp):
        // pílula redonda em cima de segmento quadradinho deixava as pontas do fundo aparecendo.
        val at = pos.coerceIn(0f, (n - 1).toFloat())
        val startR = lerpDp(full, 8.dp, at.coerceIn(0f, 1f))
        val endR = lerpDp(8.dp, full, (at - (n - 2)).coerceIn(0f, 1f))
        // nas pontas (Sistema/Escuro) o quique não pode passar da borda: a pílula "amassa" contra a parede
        // e volta, com o mesmo juice da opção do meio
        val over = kotlin.math.abs(pos - at)
        val w = segW * (1f - (over * 2.5f).coerceAtMost(.3f))
        val x = (segW + gap) * at + if (pos > at) segW - w else 0.dp
        Box(Modifier.offset(x = x).width(w).fillMaxHeight()
            .background(c.primary, corners(startR, endR)))
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            labels.forEachIndexed { i, l ->
                val k = (1f - kotlin.math.abs(pos - i)).coerceIn(0f, 1f)
                Box(Modifier.weight(1f).fillMaxHeight().clickable(sources[i], null, role = Role.RadioButton) { onSelect(i) },
                    contentAlignment = Alignment.Center) {
                    Text(l, style = MaterialTheme.typography.labelLarge, color = lerp(c.onSecondaryContainer, c.onPrimary, k))
                }
            }
        }
    }
}

private fun lerpDp(a: Dp, b: Dp, t: Float): Dp = a + (b - a) * t

/**
 * Interruptor Expressive: o botão desliza com mola (passa um pouco e volta), a cor acompanha o
 * deslizamento em vez de fazer fade separado, e mostra ✓ ligado / ✕ desligado.
 */
@Composable
fun ExpressiveSwitch(checked: Boolean, src: MutableInteractionSource, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = MaterialTheme.colorScheme
    val p by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow), label = "p")
    val pressed by src.pressedAtLeast(120)
    val thumb by animateDpAsState(if (pressed) 28.dp else 24.dp, bouncy(), label = "t")
    val k = p.coerceIn(0f, 1f)
    val a = if (enabled) 1f else .38f
    val track = lerp(c.surfaceContainerHighest, c.primary, k)
    val border = lerp(c.outline, c.primary, k)
    val thumbC = lerp(c.outline, c.onPrimary, k)
    val iconC = lerp(c.surfaceContainerHighest, c.onPrimaryContainer, k)
    Box(
        modifier.size(52.dp, 32.dp).graphicsLayer { alpha = a }.clip(CircleShape).background(track).border(2.dp, border, CircleShape),
        contentAlignment = Alignment.CenterStart,
    ) {
        // centro do botão: 16 dp desligado, 36 dp ligado (p passa de 0..1 na mola, o quique aparece aqui)
        val x = 16.dp + 20.dp * p - thumb / 2
        Box(Modifier.offset(x = x).size(thumb).clip(CircleShape).background(thumbC), contentAlignment = Alignment.Center) {
            // troca do ícone no meio do caminho: o que sai encolhe, o que entra cresce (sem fade)
            val s = kotlin.math.abs(k - .5f) * 2f
            Icon(if (k >= .5f) Icons.Default.Check else Icons.Default.Close, null, tint = iconC,
                modifier = Modifier.size(16.dp).graphicsLayer { scaleX = s; scaleY = s })
        }
    }
}

/** Linha com texto + interruptor: tocar em qualquer parte da linha (inclusive no texto) liga/desliga. */
@Composable
fun SwitchRow(
    text: String, checked: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true,
    switchBounds: MutableState<List<RoundRect>>? = null, onChange: (Boolean) -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    Row(
        modifier.fillMaxWidth()
            .toggleable(checked, src, null, enabled, Role.Switch, onChange)   // sem destaque na linha
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f).padding(end = 12.dp))
        ExpressiveSwitch(checked, src, enabled = enabled,
            modifier = if (switchBounds == null) Modifier else Modifier.onGloballyPositioned { val r = it.boundsInRoot(); switchBounds.value = listOf(RoundRect(r, CornerRadius(r.height / 2))) })
    }
}

/**
 * Menu dos "três pontinhos": abre de cima para baixo a partir do botão com mola (quique leve) e fecha
 * rápido. O DropdownMenu do Material 3 1.3 tem animação fixa e curta, sem como trocar.
 */
@Composable
fun AppMenu(expanded: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val state = remember { MutableTransitionState(false) }
    state.targetState = expanded
    if (!state.currentState && !state.targetState) return
    val margin = with(LocalDensity.current) { 8.dp.roundToPx() }
    val origin = remember { floatArrayOf(0f) }   // 0 = abre para baixo, 1 = para cima (sem espaço embaixo)
    val provider = remember(margin) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                val x = (anchorBounds.right - popupContentSize.width).coerceIn(margin, (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin))
                val below = anchorBounds.bottom + popupContentSize.height + margin <= windowSize.height
                origin[0] = if (below) 0f else 1f
                val y = if (below) anchorBounds.bottom else (anchorBounds.top - popupContentSize.height).coerceAtLeast(margin)
                return IntOffset(x, y)
            }
        }
    }
    Popup(provider, onDismiss, PopupProperties(focusable = true)) {
        val t = updateTransition(state, "menu")
        val sy by t.animateFloat({ if (targetState) spring(0.7f, 500f) else tween(130) }, "sy") { if (it) 1f else .4f }
        val sx by t.animateFloat({ if (targetState) spring(0.8f, 600f) else tween(130) }, "sx") { if (it) 1f else .85f }
        val al by t.animateFloat({ if (targetState) tween(110) else tween(130) }, "a") { if (it) 1f else 0f }
        // itens aparecem logo depois da caixa começar a abrir
        val ca by t.animateFloat({ if (targetState) tween(160, delayMillis = 60) else tween(90) }, "ca") { if (it) 1f else 0f }
        Surface(
            Modifier.graphicsLayer {
                scaleX = sx; scaleY = sy; alpha = al
                transformOrigin = TransformOrigin(1f, origin[0])
            },
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 3.dp, shadowElevation = 3.dp,
        ) {
            Column(Modifier.width(IntrinsicSize.Max).padding(vertical = 8.dp).graphicsLayer { alpha = ca }, content = content)
        }
    }
}
