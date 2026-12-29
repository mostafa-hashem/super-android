package com.superandroid.core.liquidglass

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeRenderEffect

/**
 * Procedural AGSL shaders for living mode nebula backdrops, optical glass rim refraction,
 * 3D hero glass orb, and verified cleanup purge waves. All methods are guarded by API checks.
 */
object AgslShaders {
    const val NEBULA_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float4 uBaseColor;
        uniform float4 uAccentA;
        uniform float4 uAccentB;
        uniform float2 uTilt;
        uniform float uIntensity;

        float hash(float2 p) {
            return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453123);
        }

        float noise(float2 p) {
            float2 i = floor(p);
            float2 f = fract(p);
            float2 u = f * f * (3.0 - 2.0 * f);
            return mix(
                mix(hash(i + float2(0.0, 0.0)), hash(i + float2(1.0, 0.0)), u.x),
                mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0, 1.0)), u.x),
                u.y
            );
        }

        float fbm(float2 p) {
            float v = 0.0;
            float a = 0.5;
            for (int i = 0; i < 4; i++) {
                v += a * noise(p);
                p = p * 2.02 + float2(1.7, 9.2);
                a *= 0.5;
            }
            return v;
        }

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(uResolution, float2(1.0));
            float aspect = uResolution.x / max(uResolution.y, 1.0);
            float2 p = float2((uv.x - 0.5) * aspect, uv.y - 0.5);

            float t = uTime * 0.14;
            float2 driftA = float2(sin(t * 0.8), cos(t * 0.6)) * 0.22 + uTilt * 0.06;
            float2 driftB = float2(cos(t * 0.7), sin(t * 0.9)) * 0.24 - uTilt * 0.05;

            float warp = fbm(p * 1.45 + float2(t * 0.35, -t * 0.25));
            float dA = length(p - float2(-0.22, -0.22) - driftA);
            float dB = length(p - float2(0.28, 0.16) - driftB);

            float glowA = smoothstep(1.05, 0.05, dA + (warp - 0.5) * 0.35);
            float glowB = smoothstep(1.10, 0.08, dB + (0.5 - warp) * 0.32);

            float3 col = uBaseColor.rgb;
            col = mix(col, uAccentA.rgb, glowA * uIntensity * 0.62);
            col = mix(col, uAccentB.rgb, glowB * uIntensity * 0.48);

            // Subtle 1.5% micro-grain dithering kills OLED gradient banding.
            float dither = (hash(fragCoord + fract(uTime) * 37.0) - 0.5) * 0.015;
            col += float3(dither);

            return half4(clamp(col, 0.0, 1.0), 1.0);
        }
    """

    const val HERO_ORB_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float4 uAccentA;
        uniform float4 uAccentB;
        uniform float2 uTilt;
        uniform float2 uTouch;
        uniform float uTouchStrength;
        uniform float uCollapse;

        float hash(float2 p) {
            return fract(sin(dot(p, float2(41.7, 289.3))) * 43758.5453);
        }

        half4 main(float2 fragCoord) {
            float2 uv = (fragCoord - uResolution * 0.5) / max(min(uResolution.x, uResolution.y) * 0.5, 1.0);
            float radius = mix(0.68, 0.22, uCollapse);

            // Magnetic pull toward finger touch on the orb surface.
            float2 pull = uTouch * uTouchStrength * 0.10;
            float2 p = uv - pull;
            float dist = length(p);

            // Outer ambient halo glow.
            float halo = exp(-max(dist - radius * 0.65, 0.0) * 3.8) * 0.42;
            float3 haloColor = mix(uAccentA.rgb, uAccentB.rgb, 0.5 + 0.5 * sin(atan(p.y, p.x) + uTime * 0.5));

            if (dist > radius) {
                float alpha = clamp(halo, 0.0, 0.85);
                return half4(haloColor * alpha, alpha);
            }

            float z = sqrt(max(0.0, radius * radius - dist * dist));
            float3 normal = normalize(float3(p.x, p.y, z));

            float t = uTime * 0.72;
            float swirl = sin(normal.x * 4.2 + t + sin(normal.y * 3.4 - t * 0.8)) * 0.5 + 0.5;
            float swirl2 = cos(normal.y * 5.0 - t * 1.1 + normal.z * 2.8) * 0.5 + 0.5;

            float3 core = mix(uAccentA.rgb, uAccentB.rgb, smoothstep(0.15, 0.85, swirl));
            core = mix(core, float3(1.0, 1.0, 1.0), pow(swirl2, 4.0) * 0.28);

            // Fresnel refractive glass rim with subtle chromatic dispersion.
            float fresnel = pow(1.0 - max(normal.z, 0.0), 2.8);
            float3 dispersion = float3(
                smoothstep(0.75, 1.0, dist / radius) * 0.35,
                smoothstep(0.80, 1.0, dist / radius) * 0.18,
                smoothstep(0.72, 1.0, dist / radius) * 0.45
            );

            // Specular highlight coupled to gyroscope tilt.
            float3 lightDir = normalize(float3(-0.38 + uTilt.x * 0.55, -0.45 + uTilt.y * 0.45, 0.82));
            float spec = pow(max(dot(reflect(-lightDir, normal), float3(0.0, 0.0, 1.0)), 0.0), 26.0);

            // Subtle touch ripple wave.
            float ripple = sin((length(p - uTouch * 0.4) - uTime * 1.6) * 18.0) * 0.08 * uTouchStrength;

            float3 glass = core * (0.68 + 0.32 * normal.z) + fresnel * mix(haloColor, float3(1.0), 0.55) * 0.85;
            glass += dispersion * 0.35 + float3(spec * 0.92 + ripple);

            // Inner caustic bounce near bottom rim.
            float caustic = smoothstep(0.2, 0.95, normal.y) * fresnel * 0.55;
            glass += uAccentB.rgb * caustic;

            float edgeAA = smoothstep(radius, radius - 0.018, dist);
            float dither = (hash(fragCoord) - 0.5) * 0.01;
            float3 outCol = clamp(glass + dither, 0.0, 1.0);
            float outAlpha = mix(clamp(halo, 0.0, 1.0), 0.94, edgeAA);
            return half4(outCol * outAlpha, outAlpha);
        }
    """

    const val LIQUID_RIM_AGSL = """
        uniform float2 uResolution;
        uniform float uCornerRadius;
        uniform float4 uTintColor;
        uniform float4 uAccentColor;
        uniform float2 uTilt;
        uniform float2 uTouch;
        uniform float uTouchAlpha;
        uniform float uSpecularAlpha;
        uniform float uDispersionPx;
        uniform float uTime;

        float hash(float2 p) {
            return fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453);
        }

        float sdRoundedBox(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + float2(r);
            return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
        }

        half4 main(float2 fragCoord) {
            float2 halfSize = uResolution * 0.5;
            float r = min(uCornerRadius, min(halfSize.x, halfSize.y));
            float2 p = fragCoord - halfSize;
            float d = sdRoundedBox(p, halfSize, r);
            if (d > 0.5) return half4(0.0);

            // Directional Snell-inspired rim light reacting to device tilt.
            float2 grad = normalize(p + float2(0.001));
            float2 light = normalize(float2(-0.55 + uTilt.x * 0.7, -0.75 + uTilt.y * 0.5));
            float rimMask = smoothstep(-3.2, 0.0, d) * smoothstep(0.6, -0.4, d);
            float innerBevel = smoothstep(-24.0, 0.0, d);

            float directional = clamp(dot(grad, light) * 0.5 + 0.5, 0.0, 1.0);
            float spec = pow(directional, 2.2) * uSpecularAlpha;

            // Subtle chromatic RGB wavelength offset along curved rim bevel.
            float dR = smoothstep(-2.4, 0.0, d - uDispersionPx * 0.45);
            float dB = smoothstep(-2.4, 0.0, d + uDispersionPx * 0.45);
            float3 chroma = float3(dR * 0.16, 0.06 * rimMask, dB * 0.22) * rimMask;

            // Touch-origin radial specular flare.
            float touchDist = length(fragCoord - uTouch) / max(length(uResolution) * 0.45, 1.0);
            float flare = exp(-touchDist * touchDist * 4.5) * uTouchAlpha * 0.28;

            // Soft inner caustic bounce glow.
            float caustic = innerBevel * (1.0 - directional) * 0.10;

            float3 col = uTintColor.rgb;
            col = mix(col, uAccentColor.rgb, caustic);
            col += float3(spec) * (0.65 + 0.35 * rimMask);
            col += chroma;
            col += mix(float3(1.0), uAccentColor.rgb, 0.35) * flare;

            // Micro-grain dithering.
            col += (hash(fragCoord + fract(uTime) * 19.0) - 0.5) * 0.012;

            float edge = smoothstep(0.5, -1.0, d);
            float alpha = clamp(uTintColor.a + spec * 0.55 + flare * 0.35, 0.0, 0.96) * edge;
            return half4(clamp(col, 0.0, 1.0) * alpha, alpha);
        }
    """

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createNebulaShader(): RuntimeShader = RuntimeShader(NEBULA_AGSL)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createHeroOrbShader(): RuntimeShader = RuntimeShader(HERO_ORB_AGSL)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createLiquidRimShader(): RuntimeShader = RuntimeShader(LIQUID_RIM_AGSL)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun updateColorUniform(
        shader: RuntimeShader,
        name: String,
        color: Color,
    ) {
        shader.setFloatUniform(name, color.red, color.green, color.blue, color.alpha)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun shaderBrush(shader: RuntimeShader): ShaderBrush = ShaderBrush(shader)

    @RequiresApi(Build.VERSION_CODES.S)
    fun createBlurRenderEffect(radiusPx: Float): androidx.compose.ui.graphics.RenderEffect =
        RenderEffect.createBlurEffect(
            radiusPx.coerceAtLeast(1f),
            radiusPx.coerceAtLeast(1f),
            Shader.TileMode.CLAMP,
        ).asComposeRenderEffect()
}
