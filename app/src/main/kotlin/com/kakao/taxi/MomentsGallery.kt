// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal fun galleryPermission(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_IMAGES
    else Manifest.permission.READ_EXTERNAL_STORAGE

internal data class MomentPhoto(val uri: Uri, val takenAt: Long)

/**
 * Queries up to 3 photos from MediaStore (preferring photos taken today,
 * falling back to the 3 most recent photos so Moments always feels alive).
 */
internal suspend fun Context.loadTodayMoments(since: LocalDate = LocalDate.now(), fallback: Boolean = true): List<MomentPhoto> = withContext(Dispatchers.IO) {
    if (!allowed(galleryPermission())) return@withContext emptyList()
    val startOfDaySec = since.atStartOfDay(ZoneId.systemDefault()).toEpochSecond()
    val projection = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_ADDED)
    fun query(selection: String?, args: Array<String>?): List<MomentPhoto> {
        val out = mutableListOf<MomentPhoto>()
        runCatching {
            contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                args,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                while (cursor.moveToNext() && out.size < 30) {
                    val id = cursor.getLong(idCol)
                    val sec = cursor.getLong(dateCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    out += MomentPhoto(uri, sec * 1000L)
                }
            }
        }
        return out
    }
    query("${MediaStore.Images.Media.DATE_ADDED} >= ?", arrayOf(startOfDaySec.toString()))
        .ifEmpty { if (fallback) query(null, null) else emptyList() }
}

/**
 * Samsung One UI 7 iconic scalloped flower/cloud photo frame shape (03:12, 03:16, 03:18).
 */
internal class ScallopedCloudShape(
    private val lobes: Int = 8,
    private val depth: Float = 0.075f,
    private val phaseRad: Float = 0f
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val rx = size.width / 2f * (1f - depth)
        val ry = size.height / 2f * (1f - depth)
        // Match the tangent of the scallop at both ends of every cubic, so
        // the border stays smooth when magnified on high-density displays.
        val steps = lobes * 6
        val step = 2f * PI.toFloat() / steps
        val path = Path()
        var outgoing = Offset.Zero
        for (i in 0..steps) {
            val a = if (i == steps) 0f else i * step
            val phase = lobes * a + phaseRad
            val radius = 1f + depth * cos(phase)
            val slope = -depth * lobes * sin(phase)
            val x = cos(a)
            val y = sin(a)
            val point = Offset(cx + rx * radius * x, cy + ry * radius * y)
            val tangent = Offset(rx * (slope * x - radius * y), ry * (slope * y + radius * x)) * (step / 3f)
            if (i == 0) path.moveTo(point.x, point.y) else {
                val incoming = point - tangent
                path.cubicTo(outgoing.x, outgoing.y, incoming.x, incoming.y, point.x, point.y)
            }
            outgoing = point + tangent
        }
        path.close()
        return Outline.Generic(path)
    }
}

/**
 * Organic pillowy rounded cloud shape used for the central hero photo in Samsung Moments (03:12).
 */
internal class OrganicMomentBlobShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.14f, h * 0.12f)
            cubicTo(w * 0.34f, -h * 0.02f, w * 0.72f, h * 0.01f, w * 0.88f, h * 0.14f)
            cubicTo(w * 1.03f, h * 0.28f, w * 1.01f, h * 0.72f, w * 0.86f, h * 0.88f)
            cubicTo(w * 0.70f, h * 1.02f, w * 0.28f, h * 1.01f, w * 0.13f, h * 0.87f)
            cubicTo(-w * 0.02f, h * 0.72f, -w * 0.02f, h * 0.27f, w * 0.14f, h * 0.12f)
            close()
        }
        return Outline.Generic(path)
    }
}

private val momentBorder = 4.dp

@Composable
private fun rememberThumbnail(uri: Uri?, frame: DpSize): ImageBitmap? {
    val viewport = with(LocalDensity.current) {
        val inset = 2 * momentBorder.roundToPx()
        IntSize(frame.width.roundToPx() - inset, frame.height.roundToPx() - inset)
    }
    return rememberMomentBitmap(uri, viewport, PhotoUse.Medallion)
}

@Composable
private fun rememberMomentBitmap(uri: Uri?, viewport: IntSize, use: PhotoUse): ImageBitmap? {
    if (uri == null) return null
    val resolver = LocalContext.current.contentResolver
    // Never retain the previous photo when a slot changes URI.
    return key(uri) {
        produceState<ImageBitmap?>(null, viewport, use) {
            value = withContext(Dispatchers.IO) {
                runCatching { use.decode(ImageDecoder.createSource(resolver, uri), viewport) }.getOrNull()
            }
        }.value
    }
}

/**
 * Exact Evening Brief "Memorable moments" 3-medallion collage (03:12 - 03:20):
 * - Center organic blob hero photo
 * - Top-left scalloped medallion
 * - Bottom-right scalloped medallion
 * Uses real device Gallery photos when permitted, or serene Samsung-style illustrated
 * daily moment cards (morning coffee, sunlit lake afternoon, fresh garden dinner) with
 * one-tap Gallery connect!
 */
@Composable
internal fun SamsungMemorableMomentsCollage(
    palette: SamsungBriefPalette,
    photos: List<MomentPhoto>,
    hasGalleryAccess: Boolean,
    onRequestGallery: () -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = LocalBriefMotion.current
    val floatPhase by if (motion) {
        rememberInfiniteTransition(label = "momentsFloat").animateFloat(
            initialValue = -1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(4200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "floatY"
        )
    } else remember { mutableFloatStateOf(0f) }

    var previewIndex by remember { mutableStateOf<Int?>(null) }
    val heroSize = DpSize(216.dp, 198.dp)
    val topSize = DpSize(104.dp, 104.dp)
    val bottomSize = DpSize(114.dp, 114.dp)
    val bmp0 = rememberThumbnail(photos.getOrNull(0)?.uri, heroSize)
    val bmp1 = rememberThumbnail(photos.getOrNull(1)?.uri, topSize)
    val bmp2 = rememberThumbnail(photos.getOrNull(2)?.uri, bottomSize)

    val topLeftShape = remember { ScallopedCloudShape(lobes = 7, depth = 0.085f, phaseRad = 0.3f) }
    val heroShape = remember { OrganicMomentBlobShape() }
    val bottomRightShape = remember { ScallopedCloudShape(lobes = 7, depth = 0.08f, phaseRad = 1.1f) }
    val frameBorder = if (palette.isDark) Color(0xFFCFD6E6) else Color.White

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(268.dp),
        contentAlignment = Alignment.Center
    ) {
        // Center hero organic frame
        MomentMedallion(
            shape = heroShape,
            borderColor = frameBorder,
            bitmap = bmp0,
            fallbackKind = 0,
            modifier = Modifier
                .size(heroSize)
                .offset(x = 4.dp, y = 4.dp)
                .graphicsLayer { translationY = (floatPhase * 1.5f).dp.toPx() }
                .clickable { if (hasGalleryAccess && photos.isNotEmpty()) previewIndex = 0 else onRequestGallery() }
        )

        // Top-left scalloped medallion (morning coffee vibe)
        MomentMedallion(
            shape = topLeftShape,
            borderColor = frameBorder,
            bitmap = bmp1,
            fallbackKind = 1,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 10.dp, top = 4.dp)
                .size(topSize)
                .graphicsLayer { translationY = (-floatPhase * 2.5f).dp.toPx() }
                .clickable { if (hasGalleryAccess && photos.size > 1) previewIndex = 1 else onRequestGallery() }
        )

        // Bottom-right scalloped medallion (meal/evening vibe)
        MomentMedallion(
            shape = bottomRightShape,
            borderColor = frameBorder,
            bitmap = bmp2,
            fallbackKind = 2,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 8.dp, bottom = 4.dp)
                .size(bottomSize)
                .graphicsLayer { translationY = (floatPhase * 2.2f).dp.toPx() }
                .clickable { if (hasGalleryAccess && photos.size > 2) previewIndex = 2 else onRequestGallery() }
        )

        // Subtle pill when gallery permission isn't granted yet
        if (!hasGalleryAccess) {
            Surface(
                onClick = onRequestGallery,
                shape = CircleShape,
                color = palette.cardSurface,
                border = androidx.compose.foundation.BorderStroke(0.75.dp, palette.cardBorder),
                shadowElevation = 0.dp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 14.dp, bottom = 12.dp)
            ) {
                Row(
                    Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(13.dp), tint = palette.accent)
                    Text("Use my photos", fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = palette.ink)
                }
            }
        }
    }

    previewIndex?.let { index ->
        photos.getOrNull(index)?.let {
            val thumbnail = when (index) {
                0 -> bmp0
                1 -> bmp1
                else -> bmp2
            }
            MomentViewer(photos, index, thumbnail, onClose = { previewIndex = null })
        }
    }
}

@Composable
private fun MomentViewer(photos: List<MomentPhoto>, start: Int, thumbnail: ImageBitmap?, onClose: () -> Unit) {
    val context = LocalContext.current
    val pager = rememberPagerState(initialPage = start) { photos.size }
    val uri = photos[pager.currentPage.coerceIn(photos.indices)].uri
    var showControls by remember(start) { mutableStateOf(true) }
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.84f))
                .clickable(onClickLabel = "Toggle photo controls") { showControls = !showControls }
                .safeDrawingPadding(),
            contentAlignment = Alignment.Center
        ) {
            // Keep the same space for controls even when they're hidden.
            BoxWithConstraints(
                Modifier.padding(horizontal = 16.dp, vertical = 72.dp)
                    .fillMaxWidth().fillMaxHeight(0.92f),
                contentAlignment = Alignment.Center
            ) {
                val viewport = IntSize(constraints.maxWidth, constraints.maxHeight)
                HorizontalPager(state = pager,modifier = Modifier.fillMaxSize()) { page ->
                    val photo = rememberMomentBitmap(photos[page].uri, viewport, PhotoUse.Viewer)
                        ?: thumbnail.takeIf { page == start }
                    if (photo != null) {
                        Image(bitmap = photo,contentDescription = "Memorable moment",
                            contentScale = PhotoUse.Viewer.contentScale,filterQuality = FilterQuality.High,
                            modifier = Modifier.fillMaxSize())
                    } else Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
                        Text("Photo unavailable",color = Color.White)
                    }
                }
            }
            if (showControls) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.align(Alignment.TopEnd).padding(horizontal = 16.dp, vertical = 12.dp)
                        .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                ) {
                    Icon(Icons.Default.Close, "Close", tint = Color.White)
                }
                Button(
                    onClick = { context.openMomentInGallery(uri) },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp, vertical = 12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Open in Samsung Gallery")
                }
            }
        }
    }
}

private fun Context.openMomentInGallery(uri: Uri) {
    val samsungGallery = "com.sec.android.gallery3d"
    val viewPhoto = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/*")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val options = listOf(
        Intent(viewPhoto).setPackage(samsungGallery),
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(samsungGallery),
        viewPhoto
    )
    for (intent in options) {
        try {
            startActivity(intent)
            return
        } catch (_: ActivityNotFoundException) {
            continue
        } catch (_: SecurityException) {
            continue
        }
    }
    Toast.makeText(this, "Unable to open Gallery", Toast.LENGTH_SHORT).show()
}

@Composable
private fun MomentMedallion(
    shape: Shape,
    borderColor: Color,
    bitmap: ImageBitmap?,
    fallbackKind: Int,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .shadow(6.dp, shape, clip = false, ambientColor = Color(0x33202848), spotColor = Color(0x33202848))
            .clip(shape)
            .background(borderColor)
            .padding(momentBorder)
            .clip(shape)
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = "Today's moment",
                contentScale = PhotoUse.Medallion.contentScale,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            IllustratedMomentArt(fallbackKind, Modifier.fillMaxSize())
        }
    }
}

/**
 * Serene, editorial vector scenes echoing the exact 3 Samsung Evening brief moments
 * (0: golden lakeside afternoon, 1: warm morning latte art, 2: fresh botanical bowl)
 * shown gracefully before Gallery access is granted or on days with zero photos.
 */
@Composable
private fun IllustratedMomentArt(kind: Int, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        when (kind) {
            // Hero: Golden afternoon lakeside boardwalk & soft hills
            0 -> {
                drawRect(
                    Brush.verticalGradient(
                        listOf(Color(0xFFCFE2EE), Color(0xFFEBDCCB), Color(0xFFD6B99B))
                    )
                )
                // Soft warm sun glow
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color(0xAAFFF5D6), Color.Transparent),
                        Offset(w * 0.72f, h * 0.24f),
                        w * 0.42f
                    ),
                    w * 0.42f,
                    Offset(w * 0.72f, h * 0.24f)
                )
                // Distant pine hill
                val hill = Path().apply {
                    moveTo(0f, h * 0.50f)
                    cubicTo(w * 0.28f, h * 0.34f, w * 0.62f, h * 0.46f, w, h * 0.38f)
                    lineTo(w, h * 0.64f)
                    lineTo(0f, h * 0.64f)
                    close()
                }
                drawPath(hill, Color(0xFF7B8E82))
                // Calm lake reflection
                drawRect(
                    Brush.verticalGradient(listOf(Color(0xFF93ADC2), Color(0xFF6B859C))),
                    topLeft = Offset(0f, h * 0.54f),
                    size = Size(w, h * 0.22f)
                )
                // Water shimmer bars
                repeat(5) { i ->
                    drawRoundRect(
                        Color(0x55FFF4D2),
                        topLeft = Offset(w * (0.42f + i * 0.05f), h * (0.58f + i * 0.032f)),
                        size = Size(w * (0.28f - i * 0.03f), 3.dp.toPx()),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }
                // Warm wooden dock foreground
                drawRect(
                    Brush.verticalGradient(listOf(Color(0xFFA6896E), Color(0xFF7A624D))),
                    topLeft = Offset(0f, h * 0.73f),
                    size = Size(w, h * 0.27f)
                )
                repeat(4) { i ->
                    val y = h * (0.78f + i * 0.055f)
                    drawLine(Color(0x40423021), Offset(0f, y), Offset(w, y), strokeWidth = 1.5f)
                }
                // Soft foreground sunlit notebook / calm silhouette accent
                drawRoundRect(
                    Color(0xFFF6EFE6),
                    topLeft = Offset(w * 0.36f, h * 0.64f),
                    size = Size(w * 0.28f, h * 0.14f),
                    cornerRadius = CornerRadius(12f, 12f)
                )
            }
            // Top-left: Warm cafe ceramic cup with heart latte art
            1 -> {
                drawRect(
                    Brush.linearGradient(
                        listOf(Color(0xFF9F7A54), Color(0xFF6E5034))
                    )
                )
                // Saucer shadow + saucer
                drawCircle(Color(0x3828180C), w * 0.42f, Offset(w * 0.54f, h * 0.56f))
                drawCircle(Color(0xFFF5EFE7), w * 0.40f, Offset(w * 0.50f, h * 0.52f))
                // Coffee crema
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color(0xFFD59B5E), Color(0xFFA66B36)),
                        Offset(w * 0.50f, h * 0.52f),
                        w * 0.31f
                    ),
                    w * 0.31f,
                    Offset(w * 0.50f, h * 0.52f)
                )
                // White heart foam latte art
                val cx = w * 0.50f
                val cy = h * 0.52f
                val s = w * 0.15f
                val heart = Path().apply {
                    moveTo(cx, cy + s * 0.9f)
                    cubicTo(cx - s * 1.4f, cy, cx - s * 1.1f, cy - s * 1.0f, cx, cy - s * 0.35f)
                    cubicTo(cx + s * 1.1f, cy - s * 1.0f, cx + s * 1.4f, cy, cx, cy + s * 0.9f)
                    close()
                }
                drawPath(heart, Color(0xFFFFF8EE))
                // Cup rim highlight
                drawCircle(Color(0x88FFFFFF), w * 0.33f, Offset(cx, cy), style = Stroke(width = 3.dp.toPx()))
            }
            // Bottom-right: Fresh vibrant garden bowl
            else -> {
                drawRect(
                    Brush.linearGradient(
                        listOf(Color(0xFFEAE5DC), Color(0xFFD5CEC2))
                    )
                )
                // Ceramic bowl
                drawCircle(Color(0x28302820), w * 0.43f, Offset(w * 0.52f, h * 0.55f))
                drawCircle(Color(0xFFFAF8F4), w * 0.41f, Offset(w * 0.50f, h * 0.52f))
                drawCircle(Color(0xFF4F8743), w * 0.32f, Offset(w * 0.50f, h * 0.52f))
                // Layered leafy greens & avocado slices & cherry tomatoes
                val leaves = listOf(
                    Triple(0.38f, 0.44f, Color(0xFF69A852)),
                    Triple(0.60f, 0.42f, Color(0xFF83BC5F)),
                    Triple(0.45f, 0.62f, Color(0xFF5D9A47)),
                    Triple(0.62f, 0.60f, Color(0xFFA7CF6B))
                )
                leaves.forEach { (lx, ly, col) ->
                    drawCircle(col, w * 0.13f, Offset(w * lx, h * ly))
                }
                // Warm egg / grain & tomato accents
                drawCircle(Color(0xFFFFF6D6), w * 0.10f, Offset(w * 0.42f, h * 0.46f))
                drawCircle(Color(0xFFF6B93B), w * 0.055f, Offset(w * 0.42f, h * 0.46f))
                drawCircle(Color(0xFFE65B4E), w * 0.065f, Offset(w * 0.62f, h * 0.52f))
                drawCircle(Color(0xFFE65B4E), w * 0.055f, Offset(w * 0.52f, h * 0.66f))
                rotate(25f, Offset(w * 0.5f, h * 0.5f)) {
                    drawRoundRect(
                        Color(0xFFCDE07A),
                        topLeft = Offset(w * 0.48f, h * 0.34f),
                        size = Size(w * 0.18f, h * 0.07f),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                }
            }
        }
    }
}
