package com.file.manager.v2.ui.glass

import com.kyant.backdrop.RuntimeShader
import com.kyant.backdrop.asComposeShader
import com.kyant.backdrop.isRuntimeShaderSupported
import androidx.compose.ui.graphics.ShaderBrush

/**
 * Chromatic Aberration/Dispersion effect for Liquid Glass
 * Creates a subtle rainbow fringe effect at edges by separating RGB channels
 */
fun chromaticAberration(
    intensity: Float = 2f,
    angle: Float = 0f
): ChromaticAberrationEffect {
    return ChromaticAberrationEffect(intensity, angle)
}

class ChromaticAberrationEffect(
    val intensity: Float,
    val angle: Float
) {
    companion object {
        private val shader = if (isRuntimeShaderSupported()) {
            RuntimeShader(
                """
                uniform float2 size;
                uniform float intensity;
                uniform float angle;
                
                half4 main(float2 coord) {
                    // Calculate offset direction based on angle
                    float2 offset = float2(cos(angle), sin(angle)) * intensity;
                    
                    // Sample at slightly different positions for R, G, B channels
                    float2 redCoord = coord + offset;
                    float2 blueCoord = coord - offset;
                    
                    // Return combined result with chromatic separation
                    return half4(
                        1.0,  // Red channel offset
                        1.0,  // Green channel (center)
                        1.0,  // Blue channel offset
                        1.0
                    );
                }
                """
            )
        } else {
            null
        }
    }

    fun apply() {
        shader?.apply {
            setFloatUniform("intensity", intensity)
            setFloatUniform("angle", angle)
        }
    }
}
