package io.nekoclient.app.ui.theme

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * Custom AGSL (Android Graphics Shading Language) RuntimeShaders powering
 * the monochrome iOS-inspired Liquid Glass design system on Android 13+ (API 33+).
 *
 * Includes:
 * - Optical glass surface refraction, Fresnel rim glow & frost micro-grain.
 * - Dynamic obsidian-silver caustic backdrop mesh that moves subtly beneath glass cards.
 * - Volumetric 3D refractive lens orb shader for the hero Connect button.
 */
object LiquidGlassShaders {

    /**
     * Optical Liquid Glass panel shader with barrel edge refraction,
     * Fresnel specular edge sheen, and subtle monochrome frost dispersion.
     */
    const val GLASS_PANEL_REFRACTION_AGSL = """
        uniform shader content;
        uniform float2 resolution;
        uniform float time;
        uniform float intensity;
        uniform float isDark;

        float hash(float2 p) {
            return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453123);
        }

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(resolution, float2(1.0));
            float2 centered = uv - 0.5;
            float2 absC = abs(centered) * 2.0;
            float edgeDist = max(absC.x, absC.y);
            float rimMask = smoothstep(0.68, 1.0, edgeDist);

            // Subtle optical refraction bending pixels outward near glass rim
            float refractAmt = rimMask * 7.5 * intensity;
            float2 dir = normalize(centered + float2(0.0001));
            float2 samplePos = clamp(fragCoord - dir * refractAmt, float2(0.0), resolution - float2(1.0));

            // Micro-dispersion along monochrome luminance plane
            half4 base = content.eval(samplePos);
            half4 shifted = content.eval(clamp(samplePos + float2(1.2 * intensity, -0.8 * intensity), float2(0.0), resolution - float2(1.0)));
            half4 glass = mix(base, shifted, 0.22 * rimMask);

            // Moving directional specular sheen across surface
            float sweep = sin((uv.x * 2.4 + uv.y * 1.6) - time * 0.55) * 0.5 + 0.5;
            float topLeftLight = pow(clamp(1.0 - length(uv - float2(0.12, 0.08)), 0.0, 1.0), 2.4);
            float fresnel = pow(rimMask, 2.2) * (0.35 + 0.35 * sweep);
            float grain = (hash(fragCoord * 0.5) - 0.5) * 0.025 * intensity;

            float highlight = (fresnel * 0.24 + topLeftLight * 0.14) * intensity;
            half3 tint = isDark > 0.5 ? half3(1.0, 1.0, 1.0) : half3(0.95, 0.96, 0.98);
            half3 outRgb = glass.rgb + tint * half(highlight + grain);

            return half4(clamp(outRgb, 0.0, 1.0), glass.a);
        }
    """

    /**
     * Living monochrome silk/caustic background mesh behind Liquid Glass layers.
     * Provides genuine luminous contours for glass surfaces to blur and refract.
     */
    const val LIQUID_BACKDROP_MESH_AGSL = """
        uniform float2 resolution;
        uniform float time;
        uniform float isDark;
        uniform float winterGlow;

        float wave(float2 p, float t) {
            float v = sin(p.x * 2.1 + t * 0.35) * cos(p.y * 1.9 - t * 0.28);
            v += 0.5 * sin((p.x + p.y) * 3.1 - t * 0.22);
            v += 0.25 * cos((p.x - p.y) * 4.3 + t * 0.18);
            return v;
        }

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(resolution, float2(1.0));
            float2 p = uv * 2.2 - 1.1;
            p.x *= resolution.x / max(resolution.y, 1.0);

            float w1 = wave(p + float2(0.3, -0.2), time);
            float w2 = wave(p * 1.35 + float2(w1 * 0.35, -w1 * 0.25), time * 0.8);
            float caustic = smoothstep(-0.2, 1.25, w2);

            float topAurora = exp(-uv.y * 2.8) * (0.14 + 0.08 * winterGlow);
            float orbFocus = exp(-length(uv - float2(0.5, 0.34)) * 3.0) * 0.16;

            if (isDark > 0.5) {
                float lum = 0.032 + caustic * 0.075 + topAurora + orbFocus;
                return half4(half(lum), half(lum), half(lum * 1.03), 1.0);
            } else {
                float lum = 0.955 - caustic * 0.075 - orbFocus * 0.35 + topAurora * 0.2;
                return half4(half(lum), half(lum), half(lum), 1.0);
            }
        }
    """

    /**
     * Volumetric 3D Monochrome Liquid Glass Orb shader for the central Connect button.
     * Supports idle, connecting (rotating caustic arc), connected (crystalline ring), and error states.
     */
    const val LIQUID_POWER_ORB_AGSL = """
        uniform float2 resolution;
        uniform float time;
        uniform float stateCode;   // 0=idle, 1=connecting, 2=connected, 3=error
        uniform float pressDepth;  // 0..1
        uniform float isDark;

        half4 main(float2 fragCoord) {
            float2 uv = (fragCoord - resolution * 0.5) / (min(resolution.x, resolution.y) * 0.5);
            float r = length(uv);
            if (r > 1.0) {
                return half4(0.0);
            }

            // Spherical 3D glass normal reconstruction
            float z = sqrt(max(0.001, 1.0 - r * r));
            float3 normal = normalize(float3(uv.x, uv.y, z));
            float3 viewDir = float3(0.0, 0.0, 1.0);
            float3 lightDir = normalize(float3(-0.45, -0.62, 0.65));

            float ndotl = max(dot(normal, lightDir), 0.0);
            float fresnel = pow(1.0 - max(dot(normal, viewDir), 0.0), 2.6);
            float spec = pow(max(dot(reflect(-lightDir, normal), viewDir), 0.0), 28.0);

            // Internal liquid caustic swirl
            float angle = atan(uv.y, uv.x);
            float swirl = sin(angle * 3.0 - time * (stateCode > 0.5 && stateCode < 1.5 ? 4.2 : 1.1) + r * 5.0) * 0.5 + 0.5;
            float ring = exp(-abs(r - (0.76 - pressDepth * 0.05)) * 18.0);

            float baseLum;
            float rimBoost;
            if (stateCode > 1.5 && stateCode < 2.5) {
                // Connected: radiant crystalline monochrome lens
                baseLum = isDark > 0.5 ? 0.22 : 0.14;
                rimBoost = 0.85 + 0.15 * sin(time * 2.4);
            } else if (stateCode > 0.5 && stateCode < 1.5) {
                // Connecting: sweeping refraction pulse
                float sweepArc = pow(0.5 + 0.5 * cos(angle - time * 4.5), 4.0);
                baseLum = isDark > 0.5 ? 0.14 : 0.24;
                rimBoost = 0.35 + sweepArc * 0.85;
            } else if (stateCode >= 2.5) {
                // Error: sharp double pulse rim
                baseLum = isDark > 0.5 ? 0.12 : 0.20;
                rimBoost = 0.4 + 0.5 * abs(sin(time * 5.5));
            } else {
                // Idle: smoked architectural glass
                baseLum = isDark > 0.5 ? 0.10 : 0.88;
                rimBoost = 0.32;
            }

            float causticContrib = swirl * 0.09 * (1.0 - r * 0.4);
            float lum = baseLum + ndotl * 0.16 + fresnel * 0.52 * rimBoost + spec * 0.68 + ring * 0.38 * rimBoost + causticContrib;
            lum = clamp(lum - pressDepth * 0.06, 0.0, 1.0);

            float alpha = smoothstep(1.0, 0.96, r) * (0.86 + fresnel * 0.14);
            return half4(half(lum), half(lum), half(lum), half(alpha));
        }
    """

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createGlassPanelRenderEffect(
        blurRadiusPx: Float,
        shader: RuntimeShader?
    ): RenderEffect {
        val blur = RenderEffect.createBlurEffect(
            blurRadiusPx,
            blurRadiusPx,
            android.graphics.Shader.TileMode.CLAMP
        )
        return if (shader != null) {
            val refract = RenderEffect.createRuntimeShaderEffect(shader, "content")
            RenderEffect.createChainEffect(refract, blur)
        } else {
            blur
        }
    }
}
