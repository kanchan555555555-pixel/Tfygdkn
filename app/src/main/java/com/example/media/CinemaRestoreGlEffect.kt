package com.example.media

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import kotlin.math.abs

/**
 * Single-pass OpenGL ES 2.0 GPU shader combining:
 * 1) Edge-preserving bilateral background denoising (cleans noisy/grainy old video backgrounds)
 * 2) Adaptive unsharp-mask detail sharpening (crisp foreground edges for 4K upscaling)
 * 3) Old-video color restoration (black-level & highlight recovery, haze removal, neutral white balance)
 * 4) Filmic S-curve contrast, smart vibrance (boosts muted background colors cleanly), and exposure
 *
 * Combining all 4 stages into a single shader pass eliminates multi-FBO overhead for fast large-video exports.
 */
@OptIn(UnstableApi::class)
class CinemaRestoreGlEffect(
    private val sharpness: Float,
    private val bgClean: Float,
    private val colorRestore: Float,
    private val contrast: Float,
    private val saturationDelta: Float,
    private val brightness: Float
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return CinemaRestoreShaderProgram(
            useHdr = useHdr,
            sharpness = sharpness.coerceIn(0f, 1f),
            bgClean = bgClean.coerceIn(0f, 1f),
            colorRestore = colorRestore.coerceIn(0f, 1f),
            contrast = contrast.coerceIn(-0.4f, 0.5f),
            saturationDelta = saturationDelta.coerceIn(-50f, 60f),
            brightness = brightness.coerceIn(-0.3f, 0.3f)
        )
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return sharpness <= 0.01f &&
            bgClean <= 0.01f &&
            colorRestore <= 0.01f &&
            abs(contrast) <= 0.01f &&
            abs(saturationDelta) <= 0.5f &&
            abs(brightness) <= 0.01f
    }
}

@OptIn(UnstableApi::class)
private class CinemaRestoreShaderProgram(
    useHdr: Boolean,
    private val sharpness: Float,
    private val bgClean: Float,
    private val colorRestore: Float,
    private val contrast: Float,
    private val saturationDelta: Float,
    private val brightness: Float
) : BaseGlShaderProgram(useHdr, /* texturePoolCapacity= */ 1) {

    private var glProgram: GlProgram? = null
    private var texelWidth: Float = 1f / 1920f
    private var texelHeight: Float = 1f / 1080f

    init {
        try {
            val program = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            program.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            glProgram = program
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        texelWidth = 1f / inputWidth.coerceAtLeast(1)
        texelHeight = 1f / inputHeight.coerceAtLeast(1)
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val program = glProgram ?: return
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setFloatsUniform("uTexelSize", floatArrayOf(texelWidth, texelHeight))
            program.setFloatUniform("uSharpness", sharpness * 1.1f)
            program.setFloatUniform("uBgClean", bgClean)
            program.setFloatUniform("uColorRestore", colorRestore)
            program.setFloatUniform("uContrast", contrast)
            program.setFloatUniform("uVibrance", saturationDelta / 100f)
            program.setFloatUniform("uBrightness", brightness)
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun release() {
        super.release()
        try {
            glProgram?.delete()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform vec2 uTexelSize;
            uniform float uSharpness;
            uniform float uBgClean;
            uniform float uColorRestore;
            uniform float uContrast;
            uniform float uVibrance;
            uniform float uBrightness;
            varying vec2 vTexSamplingCoord;

            float bilateralWeight(vec3 c, vec3 s) {
                vec3 d = c - s;
                float dist2 = dot(d, d);
                return exp(-dist2 * 52.0);
            }

            void main() {
                vec4 centerSample = texture2D(uTexSampler, vTexSamplingCoord);
                vec3 center = centerSample.rgb;

                // 4-neighbor sample for fast single-pass bilateral background denoise + edge sharpen
                vec3 nTop = texture2D(uTexSampler, vTexSamplingCoord + vec2(0.0, uTexelSize.y)).rgb;
                vec3 nBot = texture2D(uTexSampler, vTexSamplingCoord - vec2(0.0, uTexelSize.y)).rgb;
                vec3 nLeft = texture2D(uTexSampler, vTexSamplingCoord - vec2(uTexelSize.x, 0.0)).rgb;
                vec3 nRight = texture2D(uTexSampler, vTexSamplingCoord + vec2(uTexelSize.x, 0.0)).rgb;

                // 1. Edge-preserving background clean (smooths flat noisy areas, keeps sharp edges intact)
                float wTop = bilateralWeight(center, nTop);
                float wBot = bilateralWeight(center, nBot);
                float wLeft = bilateralWeight(center, nLeft);
                float wRight = bilateralWeight(center, nRight);
                float wSum = 1.0 + wTop + wBot + wLeft + wRight;
                vec3 denoised = (center + nTop * wTop + nBot * wBot + nLeft * wLeft + nRight * wRight) / wSum;
                vec3 baseColor = mix(center, denoised, uBgClean * 0.88);

                // 2. Adaptive unsharp mask detail crispness
                vec3 avgBlur = (nTop + nBot + nLeft + nRight) * 0.25;
                vec3 detail = baseColor - avgBlur;
                vec3 color = clamp(baseColor + detail * uSharpness, 0.0, 1.0);

                // 3. Old-video color & dynamic-range restoration (black/white stretch, shadow lift, dehaze)
                if (uColorRestore > 0.01) {
                    // Dehaze & dynamic range expansion from washed-out old footage
                    float blackPoint = 0.045 * uColorRestore;
                    float whitePoint = 1.0 - 0.035 * uColorRestore;
                    vec3 stretched = clamp((color - blackPoint) / max(whitePoint - blackPoint, 0.5), 0.0, 1.0);

                    // Lift deep shadows slightly while keeping crisp blacks and filmic highlights
                    float luma = dot(stretched, vec3(0.2126, 0.7152, 0.0722));
                    float shadowBoost = (1.0 - smoothstep(0.0, 0.45, luma)) * 0.06 * uColorRestore;
                    stretched = clamp(stretched + vec3(shadowBoost), 0.0, 1.0);

                    // Subtle cool-crisp clarity balance (removes muddy yellow/sepia age cast)
                    vec3 freshBalance = vec3(
                        stretched.r * (1.0 - 0.02 * uColorRestore),
                        stretched.g * (1.0 + 0.01 * uColorRestore),
                        stretched.b * (1.0 + 0.035 * uColorRestore)
                    );
                    color = mix(color, clamp(freshBalance, 0.0, 1.0), uColorRestore);
                }

                // 4. Filmic contrast & brightness
                color = clamp(color + vec3(uBrightness), 0.0, 1.0);
                float contrastScale = 1.0 + uContrast * 1.35;
                color = clamp((color - 0.5) * contrastScale + 0.5, 0.0, 1.0);

                // 5. Smart Vibrance (boosts dull/faded background colors more than already-rich skin tones)
                float lumaFinal = dot(color, vec3(0.2126, 0.7152, 0.0722));
                float maxCh = max(color.r, max(color.g, color.b));
                float minCh = min(color.r, min(color.g, color.b));
                float sat = maxCh - minCh;
                float smartBoost = uVibrance * (1.0 + 0.55 * (1.0 - sat));
                color = clamp(mix(vec3(lumaFinal), color, 1.0 + smartBoost), 0.0, 1.0);

                gl_FragColor = vec4(color, centerSample.a);
            }
        """
    }
}
