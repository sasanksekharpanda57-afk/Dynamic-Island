package com.harshit.dynamicisland.ui.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs

/**
 * Interruptible, low-to-medium damping spring specs tuned for the Liquid Glass theme.
 * All specs use Compose [spring] physics so mid-flight taps/swipes seamlessly preserve velocity
 * and stretch, squish, and settle like liquid at both 60Hz and 120Hz.
 */
object LiquidGlassPhysics {
    fun expandWidth(refreshRateHz: Float, bounceEnabled: Boolean): FiniteAnimationSpec<Float> =
        if (!bounceEnabled) spring(dampingRatio = 0.92f, stiffness = 460f)
        else spring(
            dampingRatio = if (refreshRateHz >= 90f) 0.58f else 0.64f,
            stiffness = if (refreshRateHz >= 90f) 320f else 280f
        )

    fun expandHeight(refreshRateHz: Float, bounceEnabled: Boolean): FiniteAnimationSpec<Float> =
        if (!bounceEnabled) spring(dampingRatio = 0.92f, stiffness = 460f)
        else spring(
            dampingRatio = if (refreshRateHz >= 90f) 0.60f else 0.66f,
            stiffness = if (refreshRateHz >= 90f) 285f else 255f
        )

    fun collapseWidth(refreshRateHz: Float, bounceEnabled: Boolean): FiniteAnimationSpec<Float> =
        if (!bounceEnabled) spring(dampingRatio = 0.92f, stiffness = 480f)
        else spring(
            dampingRatio = if (refreshRateHz >= 90f) 0.64f else 0.70f,
            stiffness = if (refreshRateHz >= 90f) 340f else 300f
        )

    fun collapseHeight(refreshRateHz: Float, bounceEnabled: Boolean): FiniteAnimationSpec<Float> =
        if (!bounceEnabled) spring(dampingRatio = 0.92f, stiffness = 480f)
        else spring(
            dampingRatio = if (refreshRateHz >= 90f) 0.66f else 0.72f,
            stiffness = if (refreshRateHz >= 90f) 315f else 280f
        )

    fun switchDimension(refreshRateHz: Float, bounceEnabled: Boolean): FiniteAnimationSpec<Float> =
        if (!bounceEnabled) spring(dampingRatio = 0.92f, stiffness = 460f)
        else spring(
            dampingRatio = if (refreshRateHz >= 90f) 0.62f else 0.68f,
            stiffness = if (refreshRateHz >= 90f) 305f else 270f
        )

    fun pressScale(bounceEnabled: Boolean): FiniteAnimationSpec<Float> =
        if (!bounceEnabled) spring(dampingRatio = 0.90f, stiffness = 480f)
        else spring(dampingRatio = 0.54f, stiffness = 310f)

    fun jiggle(refreshRateHz: Float): FiniteAnimationSpec<Float> =
        spring(
            dampingRatio = if (refreshRateHz >= 90f) 0.50f else 0.56f,
            stiffness = if (refreshRateHz >= 90f) 265f else 235f
        )

    fun dragReturn(refreshRateHz: Float): FiniteAnimationSpec<Float> =
        spring(
            dampingRatio = if (refreshRateHz >= 90f) 0.58f else 0.64f,
            stiffness = if (refreshRateHz >= 90f) 295f else 260f
        )

    fun holdCharge(): FiniteAnimationSpec<Float> =
        spring(dampingRatio = 0.64f, stiffness = 300f)

    fun appear(): FiniteAnimationSpec<Float> =
        spring(dampingRatio = 0.62f, stiffness = 270f)

    fun hide(): FiniteAnimationSpec<Float> =
        spring(dampingRatio = 0.78f, stiffness = 340f)

    fun bubbleSplit(): FiniteAnimationSpec<Float> =
        spring(dampingRatio = 0.54f, stiffness = 285f)

    fun bubbleMerge(): FiniteAnimationSpec<Float> =
        spring(dampingRatio = 0.76f, stiffness = 360f)

    fun contentScale(): FiniteAnimationSpec<Float> =
        spring(dampingRatio = 0.64f, stiffness = 310f)

    fun contentFade(): FiniteAnimationSpec<Float> =
        spring(dampingRatio = 0.88f, stiffness = 360f)

    fun contentSlide(): FiniteAnimationSpec<IntOffset> =
        spring(dampingRatio = 0.64f, stiffness = 300f)
}

/**
 * Lightweight AGSL RuntimeShader applied via RenderEffect.createRuntimeShaderEffect (API 33+).
 *
 * - Keeps the pill interior undistorted so text, icons, and OTP digits remain razor sharp.
 * - Curves optical glass refraction inward along the rounded-rect meniscus rim (SDF normal).
 * - Projects a subtle gyro-reactive specular glint and optional slow sheen sweep when active.
 * - Drives a smooth, one-shot touch-reactive liquid ripple ring on tap/press.
 * - Preserves premultiplied alpha so transparent corners outside the pill stay fully transparent.
 */
private const val LIQUID_GLASS_REFRACTION_AGSL = """
uniform shader inputShader;
uniform float2 uResolution;
uniform float uCornerRadius;
uniform float2 uTilt;
uniform float2 uTouch;
uniform float uRippleProgress;
uniform float uRippleAmp;
uniform float uRimStrength;
uniform float uShimmerPhase;
uniform float3 uTint;

float sdRoundBox(float2 p, float2 halfSize, float r) {
    float2 q = abs(p) - halfSize + float2(r);
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

float2 roundBoxNormal(float2 p, float2 halfSize, float r) {
    float2 q = abs(p) - halfSize + float2(r);
    float2 signs = float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? 1.0 : -1.0);
    if (q.x > 0.0 && q.y > 0.0) {
        return normalize(q + float2(0.0001)) * signs;
    }
    return q.x > q.y ? float2(signs.x, 0.0) : float2(0.0, signs.y);
}

half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float2 halfSize = res * 0.5;
    float maxR = min(halfSize.x, halfSize.y);
    float r = clamp(uCornerRadius, 1.0, max(maxR, 1.0));
    float2 p = fragCoord - halfSize;

    float d = sdRoundBox(p, halfSize, r);
    float insideDepth = max(-d, 0.0);

    // Subtle convex meniscus refraction concentrated strictly in the outer glass rim band
    float bandPx = clamp(min(res.x, res.y) * 0.22, 10.0, 26.0);
    float rimZone = 1.0 - smoothstep(0.0, bandPx, insideDepth);
    float meniscus = rimZone * rimZone * smoothstep(-1.5, 1.0, -d);
    float2 edgeNormal = roundBoxNormal(p, halfSize, r);
    float2 refractOffset = -edgeNormal * (meniscus * 3.2 * uRimStrength);

    // Touch-reactive radial liquid ripple (strictly skipped when uRippleAmp <= 0.001)
    float rippleRing = 0.0;
    float2 rippleOffset = float2(0.0);
    if (uRippleAmp > 0.001) {
        float2 toTouch = fragCoord - uTouch;
        float dist = max(length(toTouch), 0.0001);
        float maxRadius = max(length(res) * 0.85, 48.0);
        float waveRadius = uRippleProgress * maxRadius;
        float ringWidth = max(14.0, min(res.x, res.y) * 0.26);
        float delta = (dist - waveRadius) / ringWidth;
        float env = exp(-(delta * delta) * 2.4) * uRippleAmp;
        float waveSlope = -delta * env;
        rippleOffset = (toTouch / dist) * (waveSlope * 5.2);
        rippleRing = env;
    }

    float2 samplePos = clamp(fragCoord + refractOffset + rippleOffset, float2(0.5), res - float2(0.5));
    half4 base = inputShader.eval(samplePos);

    if (base.a <= 0.002) {
        return base;
    }

    float2 uv = fragCoord / res;
    // Directional specular glint coupled lightly to gyroscope tilt
    float2 lightDir = normalize(float2(uTilt.x * 0.85 - 0.12, -0.92 + uTilt.y * 0.35) + float2(0.0001));
    float dirSpec = clamp(dot(edgeNormal, lightDir) * 0.5 + 0.5, 0.0, 1.0);
    float crispEdge = exp(-insideDepth * 0.55);
    float edgeSheen = (crispEdge * (0.08 + 0.24 * dirSpec * dirSpec) + meniscus * 0.06) * uRimStrength;

    // Gentle diagonal glass sheen sweep only when active (uShimmerPhase < 0 pauses it completely)
    float sweepSheen = 0.0;
    if (uShimmerPhase >= 0.0) {
        float sweepCenter = mix(-0.35, 1.35, uShimmerPhase);
        float diag = uv.x * 0.84 + uv.y * 0.22 - sweepCenter;
        sweepSheen = exp(-(diag * diag) * 26.0) * 0.055 * (0.4 + 0.6 * rimZone) * uRimStrength;
    }

    float rippleGlint = rippleRing * (0.14 + 0.16 * meniscus);
    float3 glassHighlight = mix(uTint, float3(0.95, 0.98, 1.0), 0.72);
    float totalSheen = (edgeSheen + sweepSheen + rippleGlint);
    float3 outRgb = clamp(float3(base.rgb) + glassHighlight * totalSheen * float(base.a), float3(0.0), float3(base.a));

    return half4(half3(outRgb), base.a);
}
"""

/**
 * Caches a single API 33+ AGSL [RuntimeShader] and its latest [ComposeRenderEffect], recreating
 * the effect only when uniforms actually change so idle 120Hz frames allocate zero objects.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
class LiquidGlassRenderEffectHolder private constructor(
    private val shader: RuntimeShader
) {
    private var cachedEffect: ComposeRenderEffect? = null
    private var failed = false
    private var lastW = -1f
    private var lastH = -1f
    private var lastR = -1f
    private var lastTiltX = 99f
    private var lastTiltY = 99f
    private var lastTouchX = -1f
    private var lastTouchY = -1f
    private var lastRippleProgress = -1f
    private var lastRippleAmp = -1f
    private var lastRimStrength = -1f
    private var lastShimmerPhase = -99f
    private var lastTintR = -1f
    private var lastTintG = -1f
    private var lastTintB = -1f

    fun getOrUpdate(
        widthPx: Float,
        heightPx: Float,
        cornerRadiusPx: Float,
        tiltX: Float,
        tiltY: Float,
        touchX: Float,
        touchY: Float,
        rippleProgress: Float,
        rippleAmp: Float,
        rimStrength: Float,
        shimmerPhase: Float,
        tintColor: Color
    ): ComposeRenderEffect? {
        if (failed || widthPx <= 2f || heightPx <= 2f) return null
        val safeTiltX = tiltX.coerceIn(-1f, 1f)
        val safeTiltY = tiltY.coerceIn(-1f, 1f)
        val safeRim = rimStrength.coerceIn(0f, 1.25f)
        val safeRippleAmp = if (rippleAmp > 0.002f) rippleAmp.coerceIn(0f, 1f) else 0f
        val safeRippleProg = rippleProgress.coerceIn(0f, 1f)
        val safeShimmer = if (shimmerPhase >= 0f) shimmerPhase.coerceIn(0f, 1f) else -1f

        val unchanged = cachedEffect != null &&
            abs(lastW - widthPx) < 0.5f &&
            abs(lastH - heightPx) < 0.5f &&
            abs(lastR - cornerRadiusPx) < 0.5f &&
            abs(lastTiltX - safeTiltX) < 0.008f &&
            abs(lastTiltY - safeTiltY) < 0.008f &&
            abs(lastRimStrength - safeRim) < 0.01f &&
            abs(lastShimmerPhase - safeShimmer) < 0.004f &&
            abs(lastRippleAmp - safeRippleAmp) < 0.003f &&
            (safeRippleAmp <= 0f || (
                abs(lastRippleProgress - safeRippleProg) < 0.003f &&
                    abs(lastTouchX - touchX) < 1f &&
                    abs(lastTouchY - touchY) < 1f
                )) &&
            abs(lastTintR - tintColor.red) < 0.01f &&
            abs(lastTintG - tintColor.green) < 0.01f &&
            abs(lastTintB - tintColor.blue) < 0.01f

        if (unchanged) return cachedEffect

        return try {
            shader.setFloatUniform("uResolution", widthPx, heightPx)
            shader.setFloatUniform("uCornerRadius", cornerRadiusPx.coerceAtLeast(1f))
            shader.setFloatUniform("uTilt", safeTiltX, safeTiltY)
            shader.setFloatUniform("uTouch", touchX, touchY)
            shader.setFloatUniform("uRippleProgress", safeRippleProg)
            shader.setFloatUniform("uRippleAmp", safeRippleAmp)
            shader.setFloatUniform("uRimStrength", safeRim)
            shader.setFloatUniform("uShimmerPhase", safeShimmer)
            shader.setFloatUniform("uTint", tintColor.red, tintColor.green, tintColor.blue)
            val effect = RenderEffect
                .createRuntimeShaderEffect(shader, "inputShader")
                .asComposeRenderEffect()
            lastW = widthPx
            lastH = heightPx
            lastR = cornerRadiusPx
            lastTiltX = safeTiltX
            lastTiltY = safeTiltY
            lastTouchX = touchX
            lastTouchY = touchY
            lastRippleProgress = safeRippleProg
            lastRippleAmp = safeRippleAmp
            lastRimStrength = safeRim
            lastShimmerPhase = safeShimmer
            lastTintR = tintColor.red
            lastTintG = tintColor.green
            lastTintB = tintColor.blue
            cachedEffect = effect
            effect
        } catch (t: Throwable) {
            failed = true
            cachedEffect = null
            Log.w("DynamicIslandAGSL", "LiquidGlass RenderEffect fallback to frosted Canvas", t)
            null
        }
    }

    companion object {
        fun tryCreate(): LiquidGlassRenderEffectHolder? {
            return try {
                LiquidGlassRenderEffectHolder(RuntimeShader(LIQUID_GLASS_REFRACTION_AGSL))
            } catch (t: Throwable) {
                Log.w("DynamicIslandAGSL", "LiquidGlass RuntimeShader init fallback", t)
                null
            }
        }
    }
}

@Composable
fun rememberLiquidGlassRenderEffectHolder(enabled: Boolean): Any? {
    return remember(enabled) {
        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            LiquidGlassRenderEffectHolder.tryCreate()
        } else {
            null
        }
    }
}

/**
 * Reusable brush cache for the Liquid Glass surface layers (inner depth, top dome bevel,
 * bottom caustic lip, and crisp luminous specular rim) so draw frames allocate nothing at steady state.
 */
class LiquidGlassBrushCache {
    private var lastW = -1f
    private var lastH = -1f
    private var lastAccent = Color.Unspecified
    private var lastExpanded = false
    private var lastTiltX = 99f
    private var lastTiltY = 99f

    var depthWashBrush: Brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
    var topSpecularBrush: Brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
    var topLipBrush: Brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
    var bottomCausticBrush: Brush = Brush.radialGradient(listOf(Color.Transparent, Color.Transparent))
    var rimSpecularBrush: Brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
    var innerShadowBrush: Brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))

    fun ensureUpdated(
        width: Float,
        height: Float,
        density: Float,
        accent: Color,
        expanded: Boolean,
        tiltX: Float,
        tiltY: Float
    ) {
        val safeW = width.coerceAtLeast(1f)
        val safeH = height.coerceAtLeast(1f)
        val tx = tiltX.coerceIn(-1f, 1f)
        val ty = tiltY.coerceIn(-1f, 1f)

        val changed = abs(lastW - safeW) > 0.5f ||
            abs(lastH - safeH) > 0.5f ||
            lastAccent != accent ||
            lastExpanded != expanded ||
            abs(lastTiltX - tx) > 0.02f ||
            abs(lastTiltY - ty) > 0.02f

        if (!changed) return

        lastW = safeW
        lastH = safeH
        lastAccent = accent
        lastExpanded = expanded
        lastTiltX = tx
        lastTiltY = ty

        val topAlpha = if (expanded) 0.19f else 0.25f
        val midAlpha = if (expanded) 0.04f else 0.06f

        depthWashBrush = Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = topAlpha),
            0.28f to accent.copy(alpha = midAlpha),
            0.66f to Color.Black.copy(alpha = 0.22f),
            1.0f to Color.Black.copy(alpha = 0.34f),
            startY = 0f,
            endY = safeH
        )
        topSpecularBrush = Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = if (expanded) 0.28f else 0.34f),
            0.16f to Color(0xFFE0F2FE).copy(alpha = 0.09f),
            0.40f to Color.Transparent,
            startY = 0f,
            endY = (safeH * 0.48f).coerceAtLeast(1f)
        )
        val lipInset = 1.1f * density
        val lipH = (safeH - lipInset * 2f).coerceAtLeast(1f)
        topLipBrush = Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = 0.38f),
            0.24f to Color.Transparent,
            startY = lipInset,
            endY = (lipInset + lipH * 0.32f).coerceAtLeast(lipInset + 1f)
        )
        val causticCenterX = (0.50f + tx * 0.22f).coerceIn(0.18f, 0.82f) * safeW
        val causticCenterY = (0.98f + ty * 0.06f).coerceIn(0.82f, 1.04f) * safeH
        bottomCausticBrush = Brush.radialGradient(
            colors = listOf(
                accent.copy(alpha = if (expanded) 0.20f else 0.24f),
                Color(0xFFBAE6FD).copy(alpha = 0.08f),
                Color.Transparent
            ),
            center = Offset(causticCenterX, causticCenterY),
            radius = (maxOf(safeW * 0.56f, safeH * 0.88f)).coerceAtLeast(1f)
        )
        rimSpecularBrush = Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = 0.82f),
            0.22f to Color(0xFFE0F2FE).copy(alpha = 0.42f),
            0.55f to accent.copy(alpha = 0.20f),
            0.84f to Color(0xFFBAE6FD).copy(alpha = 0.30f),
            1.0f to Color.White.copy(alpha = 0.54f),
            startY = 0f,
            endY = safeH
        )
        innerShadowBrush = Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.78f to Color.Transparent,
            1.0f to Color.Black.copy(alpha = 0.28f),
            startY = 0f,
            endY = safeH
        )
    }
}

/**
 * Draws the translucent thick-curved-glass interior sheen, caustic bounce, and recessed depth.
 * Works identically on all API levels (API 28+).
 */
fun DrawScope.drawLiquidGlassSurfaceLayers(
    cache: LiquidGlassBrushCache,
    corner: CornerRadius,
    accent: Color,
    expanded: Boolean,
    rimAlpha: Float,
    topBevelEnabled: Boolean,
    tiltX: Float,
    tiltY: Float
) {
    if (rimAlpha <= 0.01f) return
    cache.ensureUpdated(
        width = size.width,
        height = size.height,
        density = density,
        accent = accent,
        expanded = expanded,
        tiltX = tiltX,
        tiltY = tiltY
    )
    drawRoundRect(
        brush = cache.depthWashBrush,
        cornerRadius = corner,
        alpha = rimAlpha
    )
    drawRoundRect(
        brush = cache.innerShadowBrush,
        cornerRadius = corner,
        alpha = rimAlpha
    )
    if (topBevelEnabled) {
        drawRoundRect(
            brush = cache.topSpecularBrush,
            cornerRadius = corner,
            alpha = rimAlpha
        )
        // Thin crisp inner lip highlight just inside the upper glass edge
        val lipInset = 1.1f * density
        val lipH = (size.height - lipInset * 2f).coerceAtLeast(1f)
        val lipW = (size.width - lipInset * 2f).coerceAtLeast(1f)
        drawRoundRect(
            brush = cache.topLipBrush,
            topLeft = Offset(lipInset, lipInset),
            size = Size(lipW, lipH),
            cornerRadius = CornerRadius((corner.x - lipInset).coerceAtLeast(1f)),
            alpha = rimAlpha,
            style = Stroke(width = 0.85f * density)
        )
    }
    drawRoundRect(
        brush = cache.bottomCausticBrush,
        cornerRadius = corner,
        alpha = rimAlpha
    )
}

/**
 * Software/pre-API-33 fallback ripple ring drawn via Canvas when RenderEffect AGSL is unavailable.
 */
fun DrawScope.drawLiquidGlassFallbackRipple(
    touchPx: Offset,
    progress: Float,
    amp: Float,
    accent: Color,
    corner: CornerRadius
) {
    if (amp <= 0.004f) return
    val p = progress.coerceIn(0f, 1f)
    val maxRadius = (kotlin.math.hypot(size.width, size.height) * 0.72f).coerceAtLeast(36f)
    val r = (p * maxRadius).coerceAtLeast(2f)
    val alpha = (amp * (1f - p * 0.35f)).coerceIn(0f, 1f)

    drawCircle(
        brush = Brush.radialGradient(
            0.0f to Color.Transparent,
            0.62f to Color.Transparent,
            0.84f to Color.White.copy(alpha = 0.24f * alpha),
            0.94f to accent.copy(alpha = 0.22f * alpha),
            1.0f to Color.Transparent,
            center = touchPx,
            radius = r
        ),
        radius = r,
        center = touchPx
    )
    drawRoundRect(
        color = Color.White.copy(alpha = 0.06f * alpha),
        cornerRadius = corner
    )
}
