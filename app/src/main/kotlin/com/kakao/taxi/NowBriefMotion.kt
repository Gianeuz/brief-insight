// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Exact Samsung One UI 7 Now Brief visual tokens matched frame-by-frame to
 * Galaxy S25 Morning brief, Midday brief, Evening brief, and Night recap.
 */
internal data class SamsungBriefPalette(
    val bgTop: Color,
    val bgMid: Color,
    val bgBottom: Color,
    val orbPrimary: Color,
    val orbSecondary: Color,
    val ink: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val accent: Color,
    val cardSurface: Color,
    val cardBorder: Color,
    val buttonSurface: Color,
    val shimmerStart: Color,
    val shimmerMid: Color,
    val shimmerEnd: Color,
    val isDark: Boolean
)

@Composable
internal fun rememberSamsungPalette(
    edition: Edition,
    dark: Boolean,
    oled: Boolean
): SamsungBriefPalette {
    val motion = LocalBriefMotion.current
    val spec = if (motion) tween<Color>(650, easing = FastOutSlowInEasing) else snap()
    val base = samsungPaletteRaw(edition, dark, oled)
    val custom = BriefControls.number("accent",0)
    val raw = if (custom == 0) base else base.copy(accent = Color(custom))
    val bgTop by animateColorAsState(raw.bgTop, spec, label = "bgTop")
    val bgMid by animateColorAsState(raw.bgMid, spec, label = "bgMid")
    val bgBottom by animateColorAsState(raw.bgBottom, spec, label = "bgBottom")
    val orbPrimary by animateColorAsState(raw.orbPrimary, spec, label = "orbPrimary")
    val orbSecondary by animateColorAsState(raw.orbSecondary, spec, label = "orbSecondary")
    val accent by animateColorAsState(raw.accent, spec, label = "accent")
    return raw.copy(
        bgTop = bgTop,
        bgMid = bgMid,
        bgBottom = bgBottom,
        orbPrimary = orbPrimary,
        orbSecondary = orbSecondary,
        accent = accent
    )
}

internal fun samsungPaletteRaw(edition: Edition, dark: Boolean, oled: Boolean): SamsungBriefPalette {
    if (dark) {
        val baseBottom = if (oled) Color(0xFF000000) else Color(0xFF0D1018)
        val cardBg = if (oled) Color(0xFF15171D) else Color(0xE01C212E)
        val cardStroke = Color.White.copy(alpha = if (oled) 0.09f else 0.11f)
        val btnBg = if (oled) Color(0xE61A1D24) else Color(0xE6222838)
        return when (edition) {
            Edition.Morning -> SamsungBriefPalette(
                bgTop = if (oled) Color(0xFF0A1424) else Color(0xFF182C4C),
                bgMid = if (oled) Color(0xFF040911) else Color(0xFF131F36),
                bgBottom = baseBottom,
                orbPrimary = Color(0x303A88F5),
                orbSecondary = Color(0x225CD6D6),
                ink = Color(0xFFF6F8FF),
                inkSecondary = Color(0xFFD2DAEA),
                inkMuted = Color(0xFF9AA5BA),
                accent = Color(0xFF7CB4FF),
                cardSurface = cardBg,
                cardBorder = cardStroke,
                buttonSurface = btnBg,
                shimmerStart = Color(0xFFFFDE73),
                shimmerMid = Color(0xFF7DE0BE),
                shimmerEnd = Color(0xFF7BB3FF),
                isDark = true
            )
            Edition.Midday -> SamsungBriefPalette(
                bgTop = if (oled) Color(0xFF0C1A14) else Color(0xFF1A3328),
                bgMid = if (oled) Color(0xFF060E0A) else Color(0xFF15241D),
                bgBottom = baseBottom,
                orbPrimary = Color(0x2B4EC286),
                orbSecondary = Color(0x24E2D078),
                ink = Color(0xFFF5FAF6),
                inkSecondary = Color(0xFFD0DDD4),
                inkMuted = Color(0xFF97A99E),
                accent = Color(0xFF7CD9A3),
                cardSurface = cardBg,
                cardBorder = cardStroke,
                buttonSurface = btnBg,
                shimmerStart = Color(0xFFF2D46E),
                shimmerMid = Color(0xFF7CE0A8),
                shimmerEnd = Color(0xFF70BA99),
                isDark = true
            )
            Edition.Evening -> SamsungBriefPalette(
                bgTop = if (oled) Color(0xFF140E26) else Color(0xFF2B224C),
                bgMid = if (oled) Color(0xFF0A0714) else Color(0xFF1E1938),
                bgBottom = baseBottom,
                orbPrimary = Color(0x328F7CF7),
                orbSecondary = Color(0x24E88EC6),
                ink = Color(0xFFF8F6FF),
                inkSecondary = Color(0xFFD8D3EC),
                inkMuted = Color(0xFFA49DBB),
                accent = Color(0xFF9DB2FF),
                cardSurface = cardBg,
                cardBorder = cardStroke,
                buttonSurface = btnBg,
                shimmerStart = Color(0xFFB59CFF),
                shimmerMid = Color(0xFFF29BD1),
                shimmerEnd = Color(0xFF83B2FF),
                isDark = true
            )
            Edition.Night -> SamsungBriefPalette(
                bgTop = if (oled) Color(0xFF0B0E22) else Color(0xFF181F44),
                bgMid = if (oled) Color(0xFF050712) else Color(0xFF12162F),
                bgBottom = baseBottom,
                orbPrimary = Color(0x2E627CF5),
                orbSecondary = Color(0x249E7DF2),
                ink = Color(0xFFF5F7FF),
                inkSecondary = Color(0xFFD0D6EC),
                inkMuted = Color(0xFF99A1BD),
                accent = Color(0xFF94ACFF),
                cardSurface = cardBg,
                cardBorder = cardStroke,
                buttonSurface = btnBg,
                shimmerStart = Color(0xFF8EA8FF),
                shimmerMid = Color(0xFFC29CFF),
                shimmerEnd = Color(0xFF6BB7FF),
                isDark = true
            )
        }
    }

    // Light mode: exact Galaxy S25 One UI 7 dreamy luminous pastel backgrounds
    val cardLight = Color.White.copy(alpha = 0.90f)
    val borderLight = Color.White.copy(alpha = 0.92f)
    val btnLight = Color.White.copy(alpha = 0.88f)
    return when (edition) {
        Edition.Morning -> SamsungBriefPalette(
            bgTop = Color(0xFFC2E1FF),
            bgMid = Color(0xFFD8EEFF),
            bgBottom = Color(0xFFEAF6FF),
            orbPrimary = Color(0x70A8D6FF),
            orbSecondary = Color(0x55D4F7FF),
            ink = Color(0xFF12151C),
            inkSecondary = Color(0xFF2B313C),
            inkMuted = Color(0xFF6E7582),
            accent = Color(0xFF3E7CE0),
            cardSurface = cardLight,
            cardBorder = borderLight,
            buttonSurface = btnLight,
            shimmerStart = Color(0xFFF5C94C),
            shimmerMid = Color(0xFF6BC49D),
            shimmerEnd = Color(0xFF427EE0),
            isDark = false
        )
        Edition.Midday -> SamsungBriefPalette(
            bgTop = Color(0xFFD5EED2),
            bgMid = Color(0xFFE6F3DA),
            bgBottom = Color(0xFFF3F6E3),
            orbPrimary = Color(0x66BFE8BF),
            orbSecondary = Color(0x66FFF4C4),
            ink = Color(0xFF141814),
            inkSecondary = Color(0xFF2D342E),
            inkMuted = Color(0xFF6D766F),
            accent = Color(0xFF4D8A62),
            cardSurface = cardLight,
            cardBorder = borderLight,
            buttonSurface = btnLight,
            shimmerStart = Color(0xFFE9C44B),
            shimmerMid = Color(0xFF67C18E),
            shimmerEnd = Color(0xFF498566),
            isDark = false
        )
        Edition.Evening -> SamsungBriefPalette(
            bgTop = Color(0xFFD4D2FB),
            bgMid = Color(0xFFE3DFFB),
            bgBottom = Color(0xFFF1EDFD),
            orbPrimary = Color(0x6BC4B8FF),
            orbSecondary = Color(0x55F7D2F0),
            ink = Color(0xFF151520),
            inkSecondary = Color(0xFF2E2F3E),
            inkMuted = Color(0xFF707285),
            accent = Color(0xFF5573E3),
            cardSurface = cardLight,
            cardBorder = borderLight,
            buttonSurface = btnLight,
            shimmerStart = Color(0xFF9C84F5),
            shimmerMid = Color(0xFF76B4A8),
            shimmerEnd = Color(0xFF4F74E0),
            isDark = false
        )
        Edition.Night -> SamsungBriefPalette(
            bgTop = Color(0xFFC8D4FA),
            bgMid = Color(0xFFDDDDFB),
            bgBottom = Color(0xFFEEEBFE),
            orbPrimary = Color(0x60A9B8FA),
            orbSecondary = Color(0x55D5C4FA),
            ink = Color(0xFF131624),
            inkSecondary = Color(0xFF2C3042),
            inkMuted = Color(0xFF6D7286),
            accent = Color(0xFF4C6AE0),
            cardSurface = cardLight,
            cardBorder = borderLight,
            buttonSurface = btnLight,
            shimmerStart = Color(0xFF7D93F5),
            shimmerMid = Color(0xFFAB87F5),
            shimmerEnd = Color(0xFF4A78E6),
            isDark = false
        )
    }
}

/**
 * Ambient luminous One UI 7 mesh-like gradient canvas with softly breathing
 * ambient color blooms (top-right and mid-left) matching the video backdrop.
 */
@Composable
internal fun Modifier.samsungBriefBackdrop(palette: SamsungBriefPalette, opening: BriefOpening = BriefOpening.Still): Modifier {
    val motion = LocalBriefMotion.current
    val drift by if (motion) {
        rememberInfiniteTransition(label = "ambientMesh").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                tween(11_000, easing = FastOutSlowInEasing),
                RepeatMode.Reverse
            ),
            label = "meshDrift"
        )
    } else {
        remember { mutableFloatStateOf(0.5f) }
    }

    // Keep shaders in local coordinates. The light moves, but its gradient never changes.
    return drawWithCache {
        val sky = Brush.verticalGradient(
            colorStops = arrayOf(0f to palette.bgTop, .52f to palette.bgMid, 1f to palette.bgBottom)
        )
        val radius = size.width * .82f
        val r1 = size.width * .88f
        val r2 = size.width * .92f
        val light = if (palette.isDark) palette.shimmerMid.copy(alpha = .18f)
            else lerp(palette.shimmerMid, Color.White, .88f).copy(alpha = .72f)
        val beam = Brush.radialGradient(listOf(light, light.copy(alpha = 0f)), Offset.Zero, radius)
        val primary = Brush.radialGradient(listOf(palette.orbPrimary, Color.Transparent), Offset.Zero, r1)
        val secondary = Brush.radialGradient(listOf(palette.orbSecondary, Color.Transparent), Offset.Zero, r2)

        onDrawBehind {
            if (size.isEmpty()) return@onDrawBehind
            drawRect(sky)
            val sweep = opening.sweep
            val phase = drift
            if (sweep < 1f) {
                translate(size.width * (-.28f + 1.65f * sweep), size.height * (.56f - .52f * sweep)) {
                    drawCircle(beam, radius, Offset.Zero, alpha = kotlin.math.sin(sweep * Math.PI).toFloat())
                }
            }
            translate(size.width * (.18f + .10f * phase + .64f * (1f - sweep)),
                size.height * (.09f + .04f * phase)) {
                drawCircle(primary, r1, Offset.Zero)
            }
            translate(size.width * (.86f - .12f * phase),
                size.height * (.58f - .05f * phase - .32f * (1f - sweep))) {
                drawCircle(secondary, r2, Offset.Zero)
            }
        }
    }
}

/**
 * Samsung Galaxy AI 4-point double sparkle glyph (seen above "Morning brief" / "Evening brief"
 * during opening animation and inside Now brief settings preview).
 */
@Composable
internal fun GalaxyAiSparkleIcon(
    modifier: Modifier = Modifier.size(24.dp),
    primaryColor: Color = Color(0xFF2D7BF6),
    secondaryColor: Color = Color(0xFF5EB8FF)
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val brush = Brush.linearGradient(
            colors = listOf(primaryColor, secondaryColor),
            start = Offset(0f, 0f),
            end = Offset(w, h)
        )
        fun fourPointStar(cx: Float, cy: Float, rx: Float, ry: Float): Path = Path().apply {
            moveTo(cx, cy - ry)
            cubicTo(cx + rx * 0.14f, cy - ry * 0.24f, cx + rx * 0.24f, cy - ry * 0.14f, cx + rx, cy)
            cubicTo(cx + rx * 0.24f, cy + ry * 0.14f, cx + rx * 0.14f, cy + ry * 0.24f, cx, cy + ry)
            cubicTo(cx - rx * 0.14f, cy + ry * 0.24f, cx - rx * 0.24f, cy + ry * 0.14f, cx - rx, cy)
            cubicTo(cx - rx * 0.24f, cy - ry * 0.14f, cx - rx * 0.14f, cy - ry * 0.24f, cx, cy - ry)
            close()
        }
        // Main large 4-point Galaxy AI star
        drawPath(fourPointStar(w * 0.56f, h * 0.52f, w * 0.40f, h * 0.44f), brush)
        // Small upper-left companion star
        drawPath(fourPointStar(w * 0.20f, h * 0.24f, w * 0.16f, h * 0.18f), brush)
    }
}

// Text observes shader state when painting. Keep the brush and the measured text
// stable while the colors or the sweep position change.
internal class MotionTextBrush(private val shader: () -> Shader) : ShaderBrush() {
    override fun createShader(size: Size): Shader = shader()
}

// Match Modifier.blur's rectangular clamp and clipping, including the original
// cutoff. Only layer properties depend on the animation clock.
internal fun Modifier.revealBlur(radius: () -> Dp) = graphicsLayer {
    val blur = radius()
    clip = blur > .2.dp
    renderEffect = if (clip) BlurEffect(blur.toPx(), blur.toPx(), TileMode.Clamp) else null
}

/**
 * Signature Samsung Now Brief opening animation:
 * 1) Galaxy AI sparkle appears above title, scales + gently rotates, then dissolves cleanly.
 * 2) Title sweeps from warm gold -> mint/sage -> blue -> crisp charcoal ink with soft blur-to-sharp reveal.
 * 3) Subtitle softly blur-unveils right beneath it.
 */
@Composable
internal fun SamsungBriefHeaderReveal(
    title: String,
    subtitle: String,
    palette: SamsungBriefPalette,
    opening: BriefOpening,
    modifier: Modifier = Modifier
) {
    val titleReveal by remember(opening) {
        derivedStateOf { (opening.header / .32f).coerceIn(0f, 1f) }
    }
    val subProgress by remember(opening) {
        derivedStateOf { ((opening.header - .43f) / (.97f - .43f)).coerceIn(0f, 1f) }
    }
    val span = with(LocalDensity.current) { 420.dp.toPx() }
    val titleBrush = remember(opening, span, palette) {
        val colors = listOf(palette.ink, palette.shimmerEnd, palette.shimmerMid,
            palette.shimmerStart, palette.shimmerStart.copy(alpha = 0f))
        if (opening === BriefOpening.Still) SolidColor(palette.ink) else {
            val solid = listOf(palette.ink, palette.ink)
            val sweep by derivedStateOf { opening.header.coerceAtMost(.96f) }
            MotionTextBrush {
                val p = sweep
                val edge = span * (1.9f * p - 1f)
                LinearGradientShader(Offset(edge, 0f), Offset(edge + span, 0f),
                    if (p >= .96f) solid else colors)
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Reserve subtle headroom for the dissolving Galaxy AI sparkle above the title
        Box(Modifier.height(22.dp), contentAlignment = Alignment.BottomStart) {
            if (opening !== BriefOpening.Still) {
                GalaxyAiSparkleIcon(
                    modifier = Modifier.size(20.dp).graphicsLayer {
                        val p = opening.header
                        val fadeIn = (p / .09f).coerceIn(0f, 1f)
                        val fadeOut = ((p - .52f) / (.76f - .52f)).coerceIn(0f, 1f)
                        val opacity = fadeIn * (1f - fadeOut)
                        alpha = if (opacity > .01f) opacity else 0f
                        scaleX = .65f + .5f * opacity
                        scaleY = scaleX
                        rotationZ = -18f + p * 95f
                    },
                    primaryColor = palette.accent,
                    secondaryColor = palette.shimmerMid
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = title,
            style = TextStyle(
                brush = titleBrush,
                fontSize = 34.sp,
                lineHeight = 40.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.6).sp
            ),
            modifier = Modifier
                .graphicsLayer {
                    alpha = titleReveal
                    translationY = (1f - titleReveal) * 3.dp.toPx()
                }
                .revealBlur { ((1f - titleReveal) * 3f).dp }
        )
        if (subtitle.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            BasicText(
                text = subtitle,
                color = { lerp(palette.accent, palette.inkSecondary, subProgress) },
                style = LocalTextStyle.current.copy(
                    fontSize = 17.5.sp,
                    lineHeight = 23.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = (-0.15).sp
                ),
                modifier = Modifier
                    .graphicsLayer {
                        alpha = subProgress
                        translationY = (1f - subProgress) * 3.dp.toPx()
                    }
                    .drawWithContent { clipRect(right = size.width * subProgress) { this@drawWithContent.drawContent() } }
                    .revealBlur { ((1f - subProgress) * 4f).dp }
            )
        }
    }
}

/**
 * Narrative caption above Samsung Now Brief cards, e.g.:
 *   "Here's your " + [energy score] + " for today."
 * Features Samsung's signature soft luminous horizontal glint across the accented phrase.
 */
@Composable
internal fun SamsungNarrativeCaption(
    prefix: String,
    highlight: String,
    suffix: String = "",
    palette: SamsungBriefPalette,
    shimmerKey: Any = highlight,
    modifier: Modifier = Modifier
) {
    val motion = LocalBriefMotion.current
    val glint = remember(shimmerKey, highlight, motion) { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(glint) {
        if (motion) {
            kotlinx.coroutines.delay(220L)
            glint.animateTo(1f, tween(BriefControls.duration(1150), easing = LinearEasing))
        }
    }

    val caption = remember(prefix, highlight, suffix, palette.accent) {
        buildAnnotatedString {
            append(prefix)
            withStyle(SpanStyle(color = palette.accent, fontWeight = FontWeight.Medium)) { append(highlight) }
            append(suffix)
        }
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val sweeping by remember(glint) { derivedStateOf { glint.value < 1f } }
    val sheen = if (!sweeping || highlight.isEmpty()) Modifier else Modifier
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val result = layout
            val start = prefix.length
            val end = start + highlight.length
            if (result == null || result.layoutInput.text != caption) {
                return@drawWithCache onDrawWithContent { drawContent() }
            }
            // Treat wrapped parts as one continuous strip in reading order.
            val runs = (result.getLineForOffset(start)..result.getLineForOffset(end - 1)).map { line ->
                val first = maxOf(start, result.getLineStart(line))
                val last = minOf(end, result.getLineEnd(line, visibleEnd = true))
                if (last > first) result.getPathForRange(first, last).getBounds() else androidx.compose.ui.geometry.Rect.Zero
            }
            val width = runs.sumOf { it.width.toDouble() }.toFloat()
            val radius = (width * .32f).coerceIn(22.dp.toPx(), 72.dp.toPx())
            val clear = Color.White.copy(alpha = 0f)
            val beam = Brush.horizontalGradient(
                listOf(clear, Color.White.copy(alpha = .92f), clear), startX = -radius, endX = radius
            )
            onDrawWithContent {
                drawContent()
                var center = captionGlintCenter(glint.value, width, radius)
                for (run in runs) {
                    if (center > -radius && center < run.width + radius) {
                        clipRect(run.left, run.top, run.right, run.bottom) {
                            translate(left = run.left + center) {
                                // Light only the painted letters, leaving the background and surrounding text alone.
                                drawRect(beam, Offset(-radius, run.top), Size(radius * 2, run.height),
                                    blendMode = BlendMode.SrcAtop)
                            }
                        }
                    }
                    center -= run.width
                }
            }
        }

    Text(
        text = caption,
        onTextLayout = { layout = it },
        color = palette.ink,
        fontSize = 16.5.sp,
        lineHeight = 23.sp,
        letterSpacing = (-0.15).sp,
        modifier = modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp).then(sheen)
    )
}

internal fun captionGlintCenter(progress: Float, width: Float, radius: Float) =
    progress * (width + 2f * radius) - radius

/**
 * Samsung One UI 7 frosted card container (24.dp corners, subtle rim, press spring).
 */
@Composable
internal fun SamsungBriefCard(
    palette: SamsungBriefPalette,
    modifier: Modifier = Modifier,
    backgroundColor: Color = palette.cardSurface,
    borderColor: Color = palette.cardBorder,
    cornerRadius: Dp = 24.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val motion = LocalBriefMotion.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (motion && pressed && onClick != null) 0.982f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 540f),
        label = "cardPress"
    )
    val shape = RoundedCornerShape(cornerRadius)
    val cardModifier = modifier
        .fillMaxWidth()
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    // Keep shadowElevation = 0.dp on translucent frosted surfaces: Android's HWUI shadow renderer
    // punches out an inner opaque-occluder rectangle inset by cornerRadius, which produces a
    // visible sharp white box surrounded by a darkened border frame whenever alpha < 1.
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = cardModifier,
            shape = shape,
            color = backgroundColor,
            contentColor = palette.ink,
            border = BorderStroke(0.75.dp, borderColor),
            shadowElevation = 0.dp,
            interactionSource = interaction
        ) {
            Column(content = content)
        }
    } else {
        Surface(
            modifier = cardModifier,
            shape = shape,
            color = backgroundColor,
            contentColor = palette.ink,
            border = BorderStroke(0.75.dp, borderColor),
            shadowElevation = 0.dp
        ) {
            Column(content = content)
        }
    }
}

/**
 * Frosted circular footer action button matching the bottom-right (!) and gear buttons
 * in Samsung Now Brief (00:23, 02:16, 03:18).
 */
@Composable
internal fun SamsungFooterCircleButton(
    palette: SamsungBriefPalette,
    contentDescription: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    val buttonBorder = if (palette.isDark) Color.White.copy(alpha = 0.16f) else palette.ink.copy(alpha = 0.08f)
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = palette.buttonSurface,
        contentColor = palette.ink,
        border = BorderStroke(0.85.dp, buttonBorder),
        shadowElevation = 0.dp,
        modifier = Modifier
            .size(44.dp)
            .semantics { this.contentDescription = contentDescription }
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            icon()
        }
    }
}
