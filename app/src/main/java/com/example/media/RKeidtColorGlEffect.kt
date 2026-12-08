package com.example.media

import android.content.Context
import android.opengl.GLES20
import android.util.Log
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.example.model.ColorCompareMode
import com.example.model.ColorCorrectionNode
import com.example.model.ColorGradeState
import com.example.model.ColorNodeType
import com.example.model.CurvesState
import com.example.model.PowerWindowType
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Shared, zero-allocation OpenGL ES 2.0/3.0 shader core with incremental dirty-flag tracking.
 *
 * Used identically by:
 *  1. [RKeidtColorGlEffect] — Media3 ExoPlayer live video playback & Media3 Transformer final export.
 *  2. [RKeidtGpuColorPreviewView] — Instant <1ms GPU-accelerated paused video & still-image grading.
 *
 * Performance optimizations:
 *  - Pre-allocated FloatArrays and direct ByteBuffer eliminate per-frame heap allocations & GC pauses.
 *  - Tracks [CurvesState], 3D LUT key, and Color Node chain independently: dragging Primary/Log/HDR
 *    wheels, Bars, Power Windows, or Qualifier triggers ZERO spline compilations and ZERO glTexImage2D uploads!
 */
internal object RKeidtColorShaderSource {
    const val VERTEX_SHADER_MEDIA3 = """
        attribute vec4 aFramePosition;
        varying vec2 vTexSamplingCoord;
        void main() {
            gl_Position = aFramePosition;
            vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
        }
    """

    // GLSurfaceView uploads Android Bitmaps top-down, so flip Y when sampling source Bitmap texture.
    const val VERTEX_SHADER_BITMAP_QUAD = """
        attribute vec2 aPosition;
        attribute vec2 aTexCoord;
        varying vec2 vTexSamplingCoord;
        void main() {
            gl_Position = vec4(aPosition, 0.0, 1.0);
            vTexSamplingCoord = aTexCoord;
        }
    """

    const val FRAGMENT_SHADER = """
        precision highp float;
        varying vec2 vTexSamplingCoord;
        uniform sampler2D uTexSampler;
        uniform sampler2D uCurvesTex;
        uniform sampler2D uLutTex;
        uniform sampler2D uMagicMaskTex;

        uniform int uBypass;
        uniform int uSplitMode;
        uniform float uSplitPos;
        uniform vec2 uTexelSize;
        uniform float uFlipWindowY; // 1.0 for Media3 bottom-up UVs, 0.0 for top-down Bitmap UVs
        uniform vec4 uCropRect;     // left, top, right, bottom in visual [0,1] coords

        // Primary
        uniform vec3 uGain;
        uniform vec3 uLift;
        uniform vec3 uOffset;
        uniform vec3 uGamma;
        uniform vec4 uPrimaryParams; // expMul, contrast, pivot, saturation
        uniform vec4 uToneBars;      // shadows, highlights, blacks, whites

        // Log
        uniform vec3 uLogShadow;
        uniform vec3 uLogMidtone;
        uniform vec3 uLogHighlight;
        uniform vec4 uLogParams;     // expMul, sat, shadowRange, highlightRange

        // 6 HDR Zones
        uniform int uHasActiveHdr;
        uniform vec4 uHdrRgbe[6];    // r, g, b, exposure
        uniform vec4 uHdrMeta[6];    // rangeMin, rangeMax, temp, sat

        // Curves
        uniform int uUseRgbCurves;
        uniform int uUseHslCurves;
        uniform vec4 uHslExtras;     // hueShift, hueSatBoost, hueLumBoost, satVsSat

        // Power Window
        uniform int uPwType;
        uniform vec4 uPwGeom;        // cx, cy, hw, hh
        uniform vec4 uPwRotFeather;  // cosA, sinA, feather, invert
        uniform vec4 uPwGrade;       // expMul, contrast, sat, temp

        // HSL Qualifier
        uniform int uQualEnabled;
        uniform int uQualMattePreview;
        uniform vec4 uQualHue;       // center, halfWidth, soft, cleanBlack
        uniform vec4 uQualSat;       // min, max, soft, cleanWhiteInv
        uniform vec4 uQualLum;       // min, max, soft, unused
        uniform vec4 uQualGrade1;    // hueShift, satAdj, lumAdj, tempAdj
        uniform vec4 uQualGrade2;    // gainR, gainG, gainB, tintAdj

        // Nodes & Spatial
        uniform vec4 uNodeParams1;   // expMul, contrast, sat, alphaGain
        uniform vec4 uNodeOffset;    // offR, offG, offB, midBoost
        uniform vec4 uSpatial;       // blur, sharpen, cstMode, filmMode
        uniform vec4 uNodeFx;        // glowAmount, noiseReduction, maskType (0..4), maskInvert
        uniform vec4 uNodeMask;      // maskCenterX, maskCenterY, maskRadius, maskFeather

        // 3D LUT
        uniform float uLutSize;
        uniform float uLutIntensity;

        // Delta Keyer / Chroma Key
        uniform int uDeltaKeyEnabled;
        uniform vec4 uDeltaKeyColor;   // keyR, keyG, keyB, mattePreview
        uniform vec4 uDeltaKeyParams;  // threshold, softness, spillSupp, despill
        uniform vec4 uDeltaKeyParams2; // edgeRefine, cleanBlack, cleanWhite, fgGain
        uniform vec4 uDeltaKeyBg;      // bgR, bgG, bgB, bgMode (0=dark, 1=solid, 2=transparent, 3=bgGain)

        // Magic Mask / Subject Segmentation Matte
        uniform vec4 uMagicMaskParams;  // enabled, showOverlay, isolateSubject, bgDim
        uniform vec4 uMagicMaskParams2; // invert, hasMatteTex, offsetX, offsetY

        float calcLuma(vec3 c) {
            return dot(c, vec3(0.2126, 0.7152, 0.0722));
        }

        float sCurve(float x, float strength) {
            float c = clamp(x, 0.0, 1.0);
            float sm = c * c * (3.0 - 2.0 * c);
            return clamp(mix(c, sm, strength), 0.0, 1.0);
        }

        vec3 rgbToHsl(vec3 c) {
            float mx = max(c.r, max(c.g, c.b));
            float mn = min(c.r, min(c.g, c.b));
            float d = mx - mn;
            float l = (mx + mn) * 0.5;
            float h = 0.0;
            float s = 0.0;
            if (d > 0.0001) {
                s = d / max(0.0001, 1.0 - abs(2.0 * l - 1.0));
                if (mx == c.r) h = 60.0 * mod((c.g - c.b) / d, 6.0);
                else if (mx == c.g) h = 60.0 * (((c.b - c.r) / d) + 2.0);
                else h = 60.0 * (((c.r - c.g) / d) + 4.0);
                if (h < 0.0) h += 360.0;
            }
            return vec3(h, clamp(s, 0.0, 1.0), clamp(l, 0.0, 1.0));
        }

        vec3 hslToRgb(vec3 hsl) {
            float h = mod(hsl.x + 720.0, 360.0);
            float s = clamp(hsl.y, 0.0, 1.0);
            float l = clamp(hsl.z, 0.0, 1.0);
            float c = (1.0 - abs(2.0 * l - 1.0)) * s;
            float x = c * (1.0 - abs(mod(h / 60.0, 2.0) - 1.0));
            float m = l - c * 0.5;
            vec3 rgb;
            if (h < 60.0) rgb = vec3(c, x, 0.0);
            else if (h < 120.0) rgb = vec3(x, c, 0.0);
            else if (h < 180.0) rgb = vec3(0.0, c, x);
            else if (h < 240.0) rgb = vec3(0.0, x, c);
            else if (h < 300.0) rgb = vec3(x, 0.0, c);
            else rgb = vec3(c, 0.0, x);
            return clamp(rgb + vec3(m), 0.0, 1.0);
        }

        vec3 sampleLut3D(vec3 rgb, float size) {
            float maxIdx = size - 1.0;
            float bScaled = clamp(rgb.b, 0.0, 1.0) * maxIdx;
            float b0 = floor(bScaled);
            float b1 = min(b0 + 1.0, maxIdx);
            float fb = bScaled - b0;
            float invW = 1.0 / (size * size);
            float rCoord = clamp(rgb.r, 0.0, 1.0) * maxIdx + 0.5;
            float gCoord = (clamp(rgb.g, 0.0, 1.0) * maxIdx + 0.5) / size;
            vec2 uv0 = vec2((b0 * size + rCoord) * invW, gCoord);
            vec2 uv1 = vec2((b1 * size + rCoord) * invW, gCoord);
            vec3 c0 = texture2D(uLutTex, uv0).rgb;
            vec3 c1 = texture2D(uLutTex, uv1).rgb;
            return mix(c0, c1, fb);
        }

        void main() {
            float visY = mix(vTexSamplingCoord.y, 1.0 - vTexSamplingCoord.y, uFlipWindowY);
            vec2 croppedVisUv = vec2(
                mix(uCropRect.x, uCropRect.z, vTexSamplingCoord.x),
                mix(uCropRect.y, uCropRect.w, visY)
            );
            vec2 sampleUv = vec2(
                croppedVisUv.x,
                mix(croppedVisUv.y, 1.0 - croppedVisUv.y, uFlipWindowY)
            );
            vec4 src = texture2D(uTexSampler, sampleUv);
            vec3 orig = src.rgb;

            if (uBypass == 1 || (uSplitMode == 1 && vTexSamplingCoord.x < uSplitPos)) {
                gl_FragColor = src;
                return;
            }

            vec3 c = orig;

            // Optional GPU Spatial Blur / Sharpen from Color Nodes
            if (uSpatial.x > 0.02) {
                vec2 off = uTexelSize * (1.0 + uSpatial.x * 3.0);
                vec3 avg = (
                    texture2D(uTexSampler, sampleUv + vec2(off.x, 0.0)).rgb +
                    texture2D(uTexSampler, sampleUv - vec2(off.x, 0.0)).rgb +
                    texture2D(uTexSampler, sampleUv + vec2(0.0, off.y)).rgb +
                    texture2D(uTexSampler, sampleUv - vec2(0.0, off.y)).rgb +
                    c
                ) * 0.2;
                c = mix(c, avg, clamp(uSpatial.x, 0.0, 1.0));
            }
            if (uSpatial.y > 0.02) {
                vec2 off = uTexelSize;
                vec3 avg = (
                    texture2D(uTexSampler, sampleUv + vec2(off.x, 0.0)).rgb +
                    texture2D(uTexSampler, sampleUv - vec2(off.x, 0.0)).rgb +
                    texture2D(uTexSampler, sampleUv + vec2(0.0, off.y)).rgb +
                    texture2D(uTexSampler, sampleUv - vec2(0.0, off.y)).rgb
                ) * 0.25;
                c = clamp(c + (c - avg) * (uSpatial.y * 1.2), 0.0, 1.0);
            }
            // Edge-preserving bilateral spatial Noise Reduction from Noise Reduction Node
            if (uNodeFx.y > 0.02) {
                vec2 nrOff = uTexelSize * (1.0 + uNodeFx.y * 2.5);
                vec3 n1 = texture2D(uTexSampler, sampleUv + vec2(nrOff.x, 0.0)).rgb;
                vec3 n2 = texture2D(uTexSampler, sampleUv - vec2(nrOff.x, 0.0)).rgb;
                vec3 n3 = texture2D(uTexSampler, sampleUv + vec2(0.0, nrOff.y)).rgb;
                vec3 n4 = texture2D(uTexSampler, sampleUv - vec2(0.0, nrOff.y)).rgb;
                float s = 0.08 + uNodeFx.y * 0.22;
                float w1 = exp(-dot(n1 - c, n1 - c) / (2.0 * s * s));
                float w2 = exp(-dot(n2 - c, n2 - c) / (2.0 * s * s));
                float w3 = exp(-dot(n3 - c, n3 - c) / (2.0 * s * s));
                float w4 = exp(-dot(n4 - c, n4 - c) / (2.0 * s * s));
                vec3 denoised = (c + n1 * w1 + n2 * w2 + n3 * w3 + n4 * w4) / (1.0 + w1 + w2 + w3 + w4);
                c = mix(c, denoised, clamp(uNodeFx.y, 0.0, 1.0));
            }

            // 1. PRIMARY WHEELS & BARS
            c = clamp((c * uPrimaryParams.x) * uGain + uLift * (vec3(1.0) - c) + uOffset, 0.0, 1.0);
            c = pow(max(c, vec3(0.0001)), uGamma);

            float l0 = calcLuma(c);
            float shW = 1.0 - smoothstep(0.05, 0.55, l0);
            float hiW = smoothstep(0.45, 0.95, l0);
            float blW = 1.0 - smoothstep(0.0, 0.25, l0);
            float whW = smoothstep(0.75, 1.0, l0);
            float tDelta = uToneBars.x * 0.28 * shW + uToneBars.y * 0.28 * hiW + uToneBars.z * 0.22 * blW + uToneBars.w * 0.22 * whW;
            c = clamp(c + vec3(tDelta), 0.0, 1.0);

            c = clamp((c - vec3(uPrimaryParams.z)) * uPrimaryParams.y + vec3(uPrimaryParams.z), 0.0, 1.0);
            float l1 = calcLuma(c);
            c = clamp(mix(vec3(l1), c, uPrimaryParams.w), 0.0, 1.0);

            // 2. LOG WHEELS
            c = clamp(c * uLogParams.x, 0.0, 1.0);
            float lLog = calcLuma(c);
            float wLogSh = 1.0 - smoothstep(0.0, uLogParams.z, lLog);
            float wLogHi = smoothstep(uLogParams.w, 1.0, lLog);
            float wLogMid = clamp(1.0 - wLogSh - wLogHi, 0.0, 1.0);
            c = clamp(c + uLogShadow * wLogSh + uLogMidtone * wLogMid + uLogHighlight * wLogHi, 0.0, 1.0);
            float lLog2 = calcLuma(c);
            c = clamp(mix(vec3(lLog2), c, uLogParams.y), 0.0, 1.0);

            // 3. 6 HDR ZONES (branch-skipped when all zones neutral for maximum GPU throughput)
            if (uHasActiveHdr == 1) {
                float baseHdrL = calcLuma(c);
                for (int i = 0; i < 6; i++) {
                    vec4 rgbe = uHdrRgbe[i];
                    vec4 meta = uHdrMeta[i];
                    float center = (meta.x + meta.y) * 0.5;
                    float halfSpan = max(0.04, (meta.y - meta.x) * 0.5);
                    float dist = abs(baseHdrL - center) / (halfSpan * 1.45);
                    if (dist < 1.0) {
                        float cs = cos(dist * 1.5707963);
                        float w = cs * cs;
                        float eMul = pow(2.0, rgbe.w * w);
                        vec3 zc = clamp(c * eMul + (rgbe.rgb + vec3(meta.z, 0.0, -meta.z)) * w, 0.0, 1.0);
                        float zl = calcLuma(zc);
                        c = clamp(mix(vec3(zl), zc, mix(1.0, meta.w, w)), 0.0, 1.0);
                    }
                }
            }

            // 4. ALL 9 CURVES (256x3 LUT Texture)
            if (uUseRgbCurves == 1) {
                float mr = texture2D(uCurvesTex, vec2(c.r, 0.1666)).r;
                float mg = texture2D(uCurvesTex, vec2(c.g, 0.1666)).r;
                float mb = texture2D(uCurvesTex, vec2(c.b, 0.1666)).r;
                c.r = texture2D(uCurvesTex, vec2(mr, 0.1666)).g;
                c.g = texture2D(uCurvesTex, vec2(mg, 0.1666)).b;
                c.b = texture2D(uCurvesTex, vec2(mb, 0.1666)).a;
            }
            if (uUseHslCurves == 1) {
                vec3 hsl = rgbToHsl(c);
                float hn = clamp(hsl.x / 360.0, 0.0, 1.0);
                float ln = clamp(hsl.z, 0.0, 1.0);
                vec4 row1 = texture2D(uCurvesTex, vec2(hn, 0.5));
                float lvs = texture2D(uCurvesTex, vec2(ln, 0.5)).a;
                float lvh = texture2D(uCurvesTex, vec2(ln, 0.8333)).r;
                float dHue = (row1.r - 0.5) * 180.0 + (lvh - 0.5) * 180.0 + uHslExtras.x;
                float dSat = (row1.g - 0.5) * 2.0 + (lvs - 0.5) * 2.0 + uHslExtras.y;
                float dLum = (row1.b - 0.5) * 0.8 + uHslExtras.z;
                hsl.x = mod(hsl.x + dHue + 720.0, 360.0);
                hsl.y = clamp(hsl.y * (1.0 + dSat) + hsl.y * uHslExtras.w, 0.0, 1.0);
                hsl.z = clamp(hsl.z + dLum, 0.0, 1.0);
                c = hslToRgb(hsl);
            }

            // 5. POWER WINDOW
            if (uPwType > 0) {
                float uvY = mix(vTexSamplingCoord.y, 1.0 - vTexSamplingCoord.y, uFlipWindowY);
                vec2 uvTop = vec2(vTexSamplingCoord.x, uvY);
                vec2 d = uvTop - uPwGeom.xy;
                vec2 r = vec2(d.x * uPwRotFeather.x - d.y * uPwRotFeather.y, d.x * uPwRotFeather.y + d.y * uPwRotFeather.x);
                float f = uPwRotFeather.z;
                float m = 0.0;
                if (uPwType == 1 || uPwType == 4) {
                    float dist = length(vec2(r.x / uPwGeom.z, r.y / uPwGeom.w));
                    m = 1.0 - smoothstep(1.0 - f, 1.0 + f * 0.5, dist);
                } else if (uPwType == 2) {
                    float dist = max(abs(r.x) / uPwGeom.z, abs(r.y) / uPwGeom.w);
                    m = 1.0 - smoothstep(1.0 - f, 1.0 + f * 0.5, dist);
                } else if (uPwType == 3) {
                    m = smoothstep(-1.0, 1.0, -r.y / (f * 0.6 + 0.04));
                }
                if (uPwRotFeather.w > 0.5) m = 1.0 - m;
                m = clamp(m, 0.0, 1.0);
                vec3 wc = clamp(c * uPwGrade.x, 0.0, 1.0);
                wc = clamp((wc - vec3(0.5)) * uPwGrade.y + vec3(0.5) + vec3(uPwGrade.w, 0.0, -uPwGrade.w), 0.0, 1.0);
                float wl = calcLuma(wc);
                wc = clamp(mix(vec3(wl), wc, uPwGrade.z), 0.0, 1.0);
                c = mix(c, wc, m);
            }

            // 6. SECONDARY HSL QUALIFIER
            if (uQualEnabled == 1) {
                vec3 qHsl = rgbToHsl(c);
                float hDist = abs(qHsl.x - uQualHue.x);
                hDist = min(hDist, 360.0 - hDist);
                float hM = 1.0 - smoothstep(uQualHue.y, uQualHue.y + uQualHue.z, hDist);
                float sM = smoothstep(uQualSat.x - uQualSat.z, uQualSat.x + uQualSat.z, qHsl.y) *
                           (1.0 - smoothstep(uQualSat.y - uQualSat.z, uQualSat.y + uQualSat.z, qHsl.y));
                float lM = smoothstep(uQualLum.x - uQualLum.z, uQualLum.x + uQualLum.z, qHsl.z) *
                           (1.0 - smoothstep(uQualLum.y - uQualLum.z, uQualLum.y + uQualLum.z, qHsl.z));
                float rawMatte = clamp(hM * sM * lM, 0.0, 1.0);
                float matte = clamp((rawMatte - uQualHue.w) / max(0.02, uQualSat.w - uQualHue.w), 0.0, 1.0);
                if (uQualMattePreview == 1) {
                    gl_FragColor = vec4(vec3(matte), src.a);
                    return;
                }
                if (matte > 0.001) {
                    qHsl.x = mod(qHsl.x + uQualGrade1.x + 720.0, 360.0);
                    qHsl.y = clamp(qHsl.y * (1.0 + uQualGrade1.y), 0.0, 1.0);
                    qHsl.z = clamp(qHsl.z + uQualGrade1.z, 0.0, 1.0);
                    vec3 sc = hslToRgb(qHsl);
                    sc = clamp(sc * uQualGrade2.rgb + vec3(uQualGrade1.w + uQualGrade2.w * 0.5, -uQualGrade2.w, -uQualGrade1.w + uQualGrade2.w * 0.5), 0.0, 1.0);
                    c = mix(c, sc, matte);
                }
            }

            // 7. COLOR NODES AGGREGATE (with optional Mask Node gating + Glow Node bloom)
            vec3 nodeC = clamp(c * uNodeParams1.x + uNodeOffset.rgb, 0.0, 1.0);
            nodeC = clamp(nodeC + uNodeOffset.w * 4.0 * nodeC * (vec3(1.0) - nodeC), 0.0, 1.0);
            nodeC = clamp((nodeC - vec3(0.5)) * uNodeParams1.y + vec3(0.5), 0.0, 1.0);
            float ln2 = calcLuma(nodeC);
            nodeC = clamp(mix(vec3(ln2), nodeC, uNodeParams1.z) * uNodeParams1.w, 0.0, 1.0);
            if (uNodeFx.z > 0.5) {
                float mUvY = mix(vTexSamplingCoord.y, 1.0 - vTexSamplingCoord.y, uFlipWindowY);
                vec2 md = vec2(vTexSamplingCoord.x, mUvY) - uNodeMask.xy;
                float mRad = max(0.05, uNodeMask.z);
                float mF = clamp(uNodeMask.w, 0.01, 0.8);
                float nm = 1.0;
                int mType = int(uNodeFx.z + 0.5);
                if (mType == 1) {
                    float d = max(abs(md.x), abs(md.y)) / mRad;
                    nm = 1.0 - smoothstep(1.0 - mF, 1.0 + mF * 0.5, d);
                } else if (mType == 2) {
                    float d = length(md) / mRad;
                    nm = 1.0 - smoothstep(1.0 - mF, 1.0 + mF * 0.5, d);
                } else if (mType == 3) {
                    float d = (abs(md.x) + abs(md.y)) / (mRad * 1.25);
                    nm = 1.0 - smoothstep(1.0 - mF, 1.0 + mF * 0.5, d);
                } else if (mType == 4) {
                    nm = smoothstep(-mRad, mRad, -md.y);
                }
                if (uNodeFx.w > 0.5) nm = 1.0 - nm;
                c = mix(c, nodeC, clamp(nm, 0.0, 1.0));
            } else {
                c = nodeC;
            }
            if (uNodeFx.x > 0.02) {
                vec2 gOff = uTexelSize * (2.5 + uNodeFx.x * 5.0);
                vec3 b0 = max(c - vec3(0.58), vec3(0.0));
                vec3 b1 = max(texture2D(uTexSampler, sampleUv + vec2(gOff.x, 0.0)).rgb - vec3(0.58), vec3(0.0));
                vec3 b2 = max(texture2D(uTexSampler, sampleUv - vec2(gOff.x, 0.0)).rgb - vec3(0.58), vec3(0.0));
                vec3 b3 = max(texture2D(uTexSampler, sampleUv + vec2(0.0, gOff.y)).rgb - vec3(0.58), vec3(0.0));
                vec3 b4 = max(texture2D(uTexSampler, sampleUv - vec2(0.0, gOff.y)).rgb - vec3(0.58), vec3(0.0));
                vec3 bloom = (b0 + b1 + b2 + b3 + b4) * 0.2;
                c = clamp(c + bloom * (uNodeFx.x * 1.45), 0.0, 1.0);
            }

            // 8. 3D .CUBE LUT TRILINEAR LOOKUP
            if (uLutSize >= 2.0 && uLutIntensity > 0.001) {
                vec3 lutRgb = sampleLut3D(c, uLutSize);
                c = mix(c, lutRgb, uLutIntensity);
            }

            // 9. FILM EMULATION & COLOR SPACE TRANSFORM
            int fm = int(uSpatial.w + 0.5);
            if (fm == 1) {
                c = clamp(vec3(sCurve(c.r, 0.16) * 1.03, sCurve(c.g, 0.14), sCurve(c.b, 0.14) * 0.93), 0.0, 1.0);
            } else if (fm == 2) {
                c = clamp(vec3(sCurve(c.r, 0.15) * 0.96, sCurve(c.g, 0.16) * 1.04, sCurve(c.b, 0.15) * 1.02), 0.0, 1.0);
            } else if (fm == 3) {
                c = clamp(vec3(sCurve(c.r, 0.18) * 1.02, sCurve(c.g, 0.14) * 0.98, sCurve(c.b, 0.14) * 1.08), 0.0, 1.0);
            } else if (fm == 4) {
                float bw = sCurve(calcLuma(c), 0.30);
                c = vec3(bw);
            }

            int cst = int(uSpatial.z + 0.5);
            if (cst == 1) {
                vec3 lin = pow(max(c, vec3(0.0001)), vec3(2.2));
                c = pow(clamp(vec3(lin.r * 1.06 - lin.g * 0.05, lin.g * 1.03 - lin.r * 0.02, lin.b * 1.05 - lin.g * 0.03), 0.0, 1.0), vec3(1.0 / 2.2));
            } else if (cst == 2) {
                vec3 lin = pow(max(c, vec3(0.0001)), vec3(2.2));
                c = pow(clamp(vec3(lin.r * 1.12 - lin.g * 0.08, lin.g * 1.06 - lin.r * 0.04, lin.b * 1.09 - lin.g * 0.06), 0.0, 1.0), vec3(1.0 / 2.4));
            } else if (cst == 3) {
                vec3 lin = pow(max(c, vec3(0.0001)), vec3(2.2));
                c = clamp(vec3(0.0928) + 0.247 * log(lin * 10.0 + vec3(1.0)) / log(10.0), 0.0, 1.0);
            } else if (cst == 4) {
                vec3 lin = pow(max(c, vec3(0.0001)), vec3(2.2)) * 1.25;
                vec3 ac = (lin * (2.51 * lin + vec3(0.03))) / (lin * (2.43 * lin + vec3(0.59)) + vec3(0.14));
                c = pow(clamp(ac, 0.0, 1.0), vec3(1.0 / 2.2));
            }

            // 10. DELTA KEYER / CHROMA KEY (Real YCbCr chrominance matte + spill/despill + BG replace)
            float outAlpha = src.a;
            if (uDeltaKeyEnabled == 1) {
                vec3 kRgb = uDeltaKeyColor.rgb;
                float cbK = -0.168736 * kRgb.r - 0.331264 * kRgb.g + 0.5 * kRgb.b;
                float crK = 0.5 * kRgb.r - 0.418688 * kRgb.g - 0.081312 * kRgb.b;
                float cbP = -0.168736 * c.r - 0.331264 * c.g + 0.5 * c.b;
                float crP = 0.5 * c.r - 0.418688 * c.g - 0.081312 * c.b;
                float chromaDist = length(vec2(cbP - cbK, crP - crK));
                float lumaDiff = abs(calcLuma(c) - calcLuma(kRgb));
                float totalDist = chromaDist * 1.15 + lumaDiff * 0.12;

                float thr = clamp(uDeltaKeyParams.x + (uDeltaKeyParams2.x - 0.2) * 0.14, 0.04, 0.85);
                float soft = clamp(uDeltaKeyParams.y, 0.01, 0.65);
                float rawA = smoothstep(thr, thr + soft, totalDist);
                float cb = clamp(uDeltaKeyParams2.y, 0.0, 0.85);
                float cw = max(cb + 0.02, 1.0 - clamp(uDeltaKeyParams2.z, 0.0, 0.85));
                float matte = clamp((rawA - cb) / max(0.02, cw - cb), 0.0, 1.0);

                if (uDeltaKeyColor.w > 0.5) {
                    gl_FragColor = vec4(vec3(matte), 1.0);
                    return;
                }

                float spillTotal = clamp(uDeltaKeyParams.z * 0.65 + uDeltaKeyParams.w * 0.55, 0.0, 1.0);
                vec3 fg = c;
                if (spillTotal > 0.01) {
                    if (kRgb.g >= kRgb.r && kRgb.g >= kRgb.b) {
                        float maxRb = max(fg.r, fg.b);
                        if (fg.g > maxRb) {
                            float ex = fg.g - maxRb;
                            fg.g = clamp(fg.g - ex * spillTotal, 0.0, 1.0);
                            fg.r = clamp(fg.r + ex * spillTotal * 0.12, 0.0, 1.0);
                            fg.b = clamp(fg.b + ex * spillTotal * 0.12, 0.0, 1.0);
                        }
                    } else if (kRgb.b >= kRgb.r && kRgb.b >= kRgb.g) {
                        float maxRg = max(fg.r, fg.g);
                        if (fg.b > maxRg) {
                            float ex = fg.b - maxRg;
                            fg.b = clamp(fg.b - ex * spillTotal, 0.0, 1.0);
                            fg.r = clamp(fg.r + ex * spillTotal * 0.10, 0.0, 1.0);
                            fg.g = clamp(fg.g + ex * spillTotal * 0.10, 0.0, 1.0);
                        }
                    }
                }
                fg = clamp(fg * uDeltaKeyParams2.w, 0.0, 1.0);
                vec3 bgCol = uDeltaKeyBg.rgb;
                if (uDeltaKeyBg.w > 1.5 && uDeltaKeyBg.w < 2.5) {
                    // Checkerboard transparent preview
                    float chk = mod(floor(croppedVisUv.x * 24.0) + floor(croppedVisUv.y * 14.0), 2.0);
                    bgCol = mix(vec3(0.11), vec3(0.18), chk);
                    outAlpha = matte;
                }
                c = mix(bgCol, fg, matte);
            }

            // 11. MAGIC MASK / SUBJECT SEGMENTATION MATTE
            if (uMagicMaskParams.x > 0.5 && uMagicMaskParams2.y > 0.5) {
                vec2 maskUv = clamp(croppedVisUv - uMagicMaskParams2.zw, vec2(0.0), vec2(1.0));
                float mm = texture2D(uMagicMaskTex, maskUv).r;
                if (uMagicMaskParams2.x > 0.5) mm = 1.0 - mm;
                mm = clamp(mm, 0.0, 1.0);
                if (uMagicMaskParams.z > 0.5) {
                    vec3 dimmedBg = c * clamp(1.0 - uMagicMaskParams.w, 0.0, 1.0);
                    c = mix(dimmedBg, c, mm);
                }
                if (uMagicMaskParams.y > 0.5) {
                    // Neon-red translucent overlay highlight over segmented subject in preview
                    c = mix(c, vec3(1.0, 0.09, 0.22), mm * 0.34);
                }
            }

            gl_FragColor = vec4(clamp(c, 0.0, 1.0), outAlpha);
        }
    """
}

/**
 * Incremental dirty-tracked state cache shared by GPU renderers.
 * Avoids rebuilding curve splines, 3D LUT textures, and node aggregates when only wheels/bars change!
 */
internal class IncrementalColorGpuState {
    private var lastCurves: CurvesState? = null
    private var lastLegacyCurveSig: Int = 0
    private var lastLutKey: String = ""
    private var lastNodes: List<ColorCorrectionNode>? = null
    private var lastColorSpace: String = ""
    private var lastFilm: String = ""

    var hasRgbCurves: Boolean = false; private set
    var hasHslCurves: Boolean = false; private set
    var currentLutSize: Int = 0; private set
    var effectiveBlur: Float = 0f; private set
    var effectiveSharpen: Float = 0f; private set
    var nodeAgg: GpuNodeAggregate = GpuNodeAggregate(); private set

    // Reusable zero-allocation scratch buffers
    val curvesDirectBuffer: ByteBuffer = ByteBuffer.allocateDirect(256 * 3 * 4).order(ByteOrder.nativeOrder())
    val vec2Buf = FloatArray(2)
    val vec3Buf = FloatArray(3)
    val vec4Buf = FloatArray(4)
    val hdrRgbeBuf = FloatArray(24)
    val hdrMetaBuf = FloatArray(24)

    data class UpdateFlags(
        val curvesDirty: Boolean,
        val lutDirty: Boolean,
        val lutToUpload: CubeLut3D?
    )

    data class GpuNodeAggregate(
        val expMul: Float = 1f,
        val contrast: Float = 1f,
        val saturation: Float = 1f,
        val alphaGain: Float = 1f,
        val offR: Float = 0f,
        val offG: Float = 0f,
        val offB: Float = 0f,
        val midBoost: Float = 0f,
        val cstMode: Int = 0,
        val filmMode: Int = 0,
        val glowAmount: Float = 0f,
        val noiseReduction: Float = 0f,
        val maskType: Int = 0,
        val maskInvert: Boolean = false,
        val maskCenterX: Float = 0.5f,
        val maskCenterY: Float = 0.5f,
        val maskRadius: Float = 0.35f,
        val maskFeather: Float = 0.15f
    )

    fun syncIncremental(grade: ColorGradeState): UpdateFlags {
        // 1. Check Curves ONLY if CurvesState or legacy curve scalars changed
        var legacySig = grade.curveLuma.toBits()
        legacySig = 31 * legacySig + grade.curveRed.toBits()
        legacySig = 31 * legacySig + grade.curveGreen.toBits()
        legacySig = 31 * legacySig + grade.curveBlue.toBits()
        legacySig = 31 * legacySig + grade.hueShift.toBits()
        legacySig = 31 * legacySig + grade.hueSatBoost.toBits()
        legacySig = 31 * legacySig + grade.hueLumBoost.toBits()
        legacySig = 31 * legacySig + grade.lumVsSat.toBits()
        legacySig = 31 * legacySig + grade.satVsSat.toBits()

        val curvesDirty = lastCurves == null || grade.curves != lastCurves || legacySig != lastLegacyCurveSig
        if (curvesDirty) {
            lastCurves = grade.curves
            lastLegacyCurveSig = legacySig
            val compiled = ColorProcessingEngine.compile(grade)
            hasRgbCurves = compiled.hasActiveCurves
            hasHslCurves = compiled.hasActiveHslCurves
            val packed = compiled.packCurvesTexture256x3Rgba()
            curvesDirectBuffer.clear()
            curvesDirectBuffer.put(packed)
            curvesDirectBuffer.position(0)
        }

        // 2. Check 3D LUT ONLY if lutFilePath or lutName changed
        val lutKey = "${grade.lutFilePath}|${grade.lutName}"
        var lutDirty = false
        var lutObj: CubeLut3D? = null
        if (lutKey != lastLutKey) {
            lastLutKey = lutKey
            lutDirty = true
            lutObj = CubeLutEngine.resolveForGrade(grade)
            currentLutSize = lutObj?.size ?: 0
        }

        // 3. Check Color Node DAG + CST + Film Emulation ONLY if nodes/space/film changed
        if (lastNodes == null || grade.colorNodes != lastNodes || grade.colorSpace != lastColorSpace || grade.filmEmulation != lastFilm) {
            lastNodes = grade.colorNodes
            lastColorSpace = grade.colorSpace
            lastFilm = grade.filmEmulation
            recomputeNodes(grade)
        }

        return UpdateFlags(curvesDirty = curvesDirty, lutDirty = lutDirty, lutToUpload = lutObj)
    }

    private fun recomputeNodes(grade: ColorGradeState) {
        var exp = 0f
        var contrast = 1f
        var sat = 1f
        var alpha = 1f
        var offR = 0f
        var offG = 0f
        var offB = 0f
        var midBoost = 0f
        var blur = 0f
        var sharpen = 0f
        var glow = 0f
        var nr = 0f
        var maskType = 0
        var maskInvert = false
        var maskCx = 0.5f
        var maskCy = 0.5f
        var maskRadius = 0.35f
        var maskFeather = 0.15f
        var cstTarget = grade.colorSpace

        val enabled = grade.colorNodes.filter { it.enabled }
        val parallelCount = enabled.count {
            it.parallel || it.nodeType == ColorNodeType.PARALLEL.name || it.nodeType == ColorNodeType.PARALLEL_MIXER.name
        }.coerceAtLeast(1)

        enabled.forEach { n ->
            val type = runCatching { ColorNodeType.valueOf(n.nodeType) }.getOrDefault(ColorNodeType.SERIAL)
            val w = when {
                type == ColorNodeType.PARALLEL || type == ColorNodeType.PARALLEL_MIXER || n.parallel ->
                    (1f / parallelCount) * n.mixAmount
                type == ColorNodeType.LAYER || type == ColorNodeType.LAYER_MIXER ->
                    n.mixAmount * 0.85f
                else -> n.mixAmount
            }.coerceIn(0f, 1f)

            exp += n.exposure * w
            contrast *= (1f + (n.contrast - 1f) * w)
            sat *= (1f + (n.saturation - 1f) * w)
            offR += (n.offset.r * 0.35f + n.offset.master * 0.35f + n.lift.r * 0.2f + n.temperature * 0.14f + n.tint * 0.05f) * w
            offG += (n.offset.g * 0.35f + n.offset.master * 0.35f + n.lift.g * 0.2f - n.tint * 0.10f) * w
            offB += (n.offset.b * 0.35f + n.offset.master * 0.35f + n.lift.b * 0.2f - n.temperature * 0.14f + n.tint * 0.05f) * w
            if (type == ColorNodeType.RGB_CURVES) midBoost += n.curveMidBoost * 0.35f * w
            if (type == ColorNodeType.HDR) exp += n.hdrZoneBoost * 0.45f * w
            if (type == ColorNodeType.COLOR_BALANCE) {
                offR += (n.balanceShadows * 0.16f + n.balanceHighlights * 0.14f) * w
                offB -= (n.balanceShadows * 0.14f - n.balanceHighlights * 0.10f) * w
                midBoost += n.balanceMidtones * 0.28f * w
            }
            if (type == ColorNodeType.BLUR) blur = maxOf(blur, n.blurAmount * w)
            if (type == ColorNodeType.SHARPEN) sharpen = maxOf(sharpen, n.sharpenAmount * w)
            if (type == ColorNodeType.GLOW) glow = maxOf(glow, n.glowAmount * w)
            if (type == ColorNodeType.NOISE_REDUCTION) nr = maxOf(nr, n.noiseReduction * w)
            if (type == ColorNodeType.RECTANGLE_MASK || type == ColorNodeType.CIRCLE_MASK ||
                type == ColorNodeType.POLYGON_MASK || type == ColorNodeType.GRADIENT_MASK
            ) {
                maskType = when (type) {
                    ColorNodeType.RECTANGLE_MASK -> 1
                    ColorNodeType.CIRCLE_MASK -> 2
                    ColorNodeType.POLYGON_MASK -> 3
                    else -> 4
                }
                maskInvert = n.maskInvert
                maskCx = n.maskCenterX
                maskCy = n.maskCenterY
                maskRadius = n.maskRadius
                maskFeather = n.maskFeather
            }
            if (type == ColorNodeType.ALPHA_OUTPUT) alpha *= n.alphaGain.coerceIn(0f, 2f)
            if (type == ColorNodeType.COLOR_SPACE_TRANSFORM && n.targetColorSpace != "Rec.709") {
                cstTarget = n.targetColorSpace
            }
        }

        effectiveBlur = blur.coerceIn(0f, 1f)
        effectiveSharpen = sharpen.coerceIn(0f, 1f)

        val cstMode = when (cstTarget) {
            "Display P3" -> 1
            "Rec.2020" -> 2
            "Log-C" -> 3
            "ACEScct" -> 4
            else -> 0
        }
        val filmMode = when (grade.filmEmulation) {
            "Kodak 2383" -> 1
            "Fuji 3513" -> 2
            "CineStill 800T" -> 3
            "B&W Tri-X" -> 4
            else -> 0
        }

        nodeAgg = GpuNodeAggregate(
            expMul = 2.0.pow(exp.coerceIn(-3f, 3f).toDouble()).toFloat(),
            contrast = contrast.coerceIn(0.25f, 3f),
            saturation = sat.coerceIn(0f, 3f),
            alphaGain = alpha.coerceIn(0f, 2f),
            offR = offR,
            offG = offG,
            offB = offB,
            midBoost = midBoost,
            cstMode = cstMode,
            filmMode = filmMode,
            glowAmount = glow.coerceIn(0f, 1f),
            noiseReduction = nr.coerceIn(0f, 1f),
            maskType = maskType,
            maskInvert = maskInvert,
            maskCenterX = maskCx,
            maskCenterY = maskCy,
            maskRadius = maskRadius,
            maskFeather = maskFeather
        )
    }

    fun fillHdrBuffers(grade: ColorGradeState): Boolean {
        val hs = grade.hdrState
        val zones = arrayOf(
            hs.black,
            hs.dark,
            hs.shadow,
            hs.light,
            hs.highlight,
            hs.specular
        )
        val extraExp = floatArrayOf(0f, grade.hdrDark, 0f, grade.hdrLight, 0f, grade.hdrSpecular)
        var anyActive = false
        for (idx in 0 until 6) {
            val z = zones[idx]
            val exp = z.exposure + extraExp[idx]
            if (kotlin.math.abs(z.r) > 0.002f || kotlin.math.abs(z.g) > 0.002f ||
                kotlin.math.abs(z.b) > 0.002f || kotlin.math.abs(exp) > 0.002f ||
                kotlin.math.abs(z.temperature) > 0.002f || kotlin.math.abs(z.saturation - 1f) > 0.002f
            ) {
                anyActive = true
            }
            val base = idx * 4
            hdrRgbeBuf[base] = z.r * 0.35f
            hdrRgbeBuf[base + 1] = z.g * 0.35f
            hdrRgbeBuf[base + 2] = z.b * 0.35f
            hdrRgbeBuf[base + 3] = exp * 0.75f
            hdrMetaBuf[base] = z.rangeMin.coerceIn(0f, 0.98f)
            hdrMetaBuf[base + 1] = z.rangeMax.coerceIn(z.rangeMin + 0.02f, 1f)
            hdrMetaBuf[base + 2] = z.temperature * 0.14f
            hdrMetaBuf[base + 3] = z.saturation
        }
        return anyActive
    }
}

/**
 * Unified GPU OpenGL ES 2.0/3.0 Media3 GlEffect running the complete RKeidt Color Page
 * grading pipeline identically in BOTH live ExoPlayer preview (`setVideoEffects`) and
 * Media3 Transformer final video export (`RealExportEngine`).
 */
@UnstableApi
class RKeidtColorGlEffect(
    private val gradeProvider: () -> ColorGradeState,
    private val compareModeProvider: () -> ColorCompareMode = { ColorCompareMode.OFF },
    private val splitPosProvider: () -> Float = { 0.5f },
    private val usePresentationTimeForKeyframes: Boolean = false,
    private val recordTelemetry: Boolean = false,
    private val cropRectProvider: () -> FloatArray = { floatArrayOf(0f, 0f, 1f, 1f) },
    private val isExportMode: Boolean = false
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return RKeidtColorGlShaderProgram(
            useHdr = useHdr,
            gradeProvider = gradeProvider,
            compareModeProvider = compareModeProvider,
            splitPosProvider = splitPosProvider,
            usePresentationTimeForKeyframes = usePresentationTimeForKeyframes,
            recordTelemetry = recordTelemetry,
            cropRectProvider = cropRectProvider,
            isExportMode = isExportMode
        )
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = false
}

@UnstableApi
private class RKeidtColorGlShaderProgram(
    useHdr: Boolean,
    private val gradeProvider: () -> ColorGradeState,
    private val compareModeProvider: () -> ColorCompareMode,
    private val splitPosProvider: () -> Float,
    private val usePresentationTimeForKeyframes: Boolean,
    private val recordTelemetry: Boolean,
    private val cropRectProvider: () -> FloatArray,
    private val isExportMode: Boolean
) : BaseGlShaderProgram(useHdr, /* texturePoolCapacity= */ 1) {

    private var glProgram: GlProgram? = null
    private var curvesTexId: Int = 0
    private var lutTexId: Int = 0
    private var magicMaskTexId: Int = 0
    private var uploadedMagicMaskVersion: Int = -1
    private var frameWidth: Int = 1280
    private var frameHeight: Int = 720
    private val gpuState = IncrementalColorGpuState()

    init {
        try {
            val program = GlProgram(
                RKeidtColorShaderSource.VERTEX_SHADER_MEDIA3,
                RKeidtColorShaderSource.FRAGMENT_SHADER
            )
            program.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            glProgram = program
            curvesTexId = createTexture2D()
            lutTexId = createTexture2D()
            magicMaskTexId = createTexture2D()
            uploadDummyLut()
            uploadDummyMagicMask()
            val flags = gpuState.syncIncremental(ColorGradeState())
            if (flags.curvesDirty) uploadCurvesTexture()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize RKeidtColorGlShaderProgram: ${e.message}", e)
            throw VideoFrameProcessingException(e)
        }
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        frameWidth = inputWidth.coerceAtLeast(1)
        frameHeight = inputHeight.coerceAtLeast(1)
        return Size(frameWidth, frameHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val program = glProgram ?: return
        val tStartNs = if (recordTelemetry) System.nanoTime() else 0L

        val grade = gradeProvider()
        val compareMode = compareModeProvider()
        val splitPos = splitPosProvider().coerceIn(0.05f, 0.95f)

        // Incremental dirty check: ZERO curve recompiles & ZERO texture uploads when only wheels/bars move!
        val flags = gpuState.syncIncremental(grade)
        if (flags.curvesDirty) uploadCurvesTexture()
        if (flags.lutDirty) {
            val lut3d = flags.lutToUpload
            if (lut3d != null) uploadLutTexture(lut3d) else uploadDummyLut()
        }

        val activeMatte = if (grade.magicMask.enabled) MagicMaskMatteStore.getMatte() else null
        if (activeMatte != null && activeMatte.version != uploadedMagicMaskVersion) {
            uploadMagicMaskTexture(activeMatte)
            uploadedMagicMaskVersion = activeMatte.version
        }

        val timeMs = if (usePresentationTimeForKeyframes) presentationTimeUs / 1000L else 0L
        val pw = ColorProcessingEngine.resolvePowerWindow(grade, timeMs)
        val pwType = runCatching { PowerWindowType.valueOf(pw.type) }.getOrDefault(PowerWindowType.NONE)
        val q = ColorProcessingEngine.resolveQualifier(grade)
        val nodeAgg = gpuState.nodeAgg
        val crop = cropRectProvider()

        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setSamplerTexIdUniform("uCurvesTex", curvesTexId, 1)
            program.setSamplerTexIdUniform("uLutTex", lutTexId, 2)
            program.setSamplerTexIdUniform("uMagicMaskTex", magicMaskTexId, 3)

            val bypass = if (grade.bypassAll || compareMode == ColorCompareMode.BEFORE_AFTER) 1 else 0
            val splitMode = if (compareMode == ColorCompareMode.SPLIT_SCREEN && !grade.bypassAll) 1 else 0
            program.setIntUniform("uBypass", bypass)
            program.setIntUniform("uSplitMode", splitMode)
            program.setFloatUniform("uSplitPos", splitPos)
            program.setFloatUniform("uFlipWindowY", 1f)

            val v4Crop = gpuState.vec4Buf
            v4Crop[0] = crop.getOrElse(0) { 0f }.coerceIn(0f, 0.9f)
            v4Crop[1] = crop.getOrElse(1) { 0f }.coerceIn(0f, 0.9f)
            v4Crop[2] = crop.getOrElse(2) { 1f }.coerceIn(v4Crop[0] + 0.05f, 1f)
            v4Crop[3] = crop.getOrElse(3) { 1f }.coerceIn(v4Crop[1] + 0.05f, 1f)
            program.setFloatsUniform("uCropRect", v4Crop)

            val v2 = gpuState.vec2Buf
            v2[0] = 1f / frameWidth; v2[1] = 1f / frameHeight
            program.setFloatsUniform("uTexelSize", v2)

            // Primary Wheels & Bars (zero-allocation reusable arrays)
            val v3 = gpuState.vec3Buf
            val v4 = gpuState.vec4Buf
            v3[0] = (1f + grade.gain.r * 0.85f + grade.gain.master * 0.7f + grade.balanceR * 0.4f).coerceIn(0.1f, 3.5f)
            v3[1] = (1f + grade.gain.g * 0.85f + grade.gain.master * 0.7f + grade.balanceG * 0.4f).coerceIn(0.1f, 3.5f)
            v3[2] = (1f + grade.gain.b * 0.85f + grade.gain.master * 0.7f + grade.balanceB * 0.4f).coerceIn(0.1f, 3.5f)
            program.setFloatsUniform("uGain", v3)

            v3[0] = (grade.lift.r * 0.45f + grade.lift.master * 0.35f).coerceIn(-0.6f, 0.6f)
            v3[1] = (grade.lift.g * 0.45f + grade.lift.master * 0.35f).coerceIn(-0.6f, 0.6f)
            v3[2] = (grade.lift.b * 0.45f + grade.lift.master * 0.35f).coerceIn(-0.6f, 0.6f)
            program.setFloatsUniform("uLift", v3)

            v3[0] = grade.offset.r * 0.35f + grade.offset.master * 0.35f + grade.temperature * 0.14f + grade.tint * 0.05f
            v3[1] = grade.offset.g * 0.35f + grade.offset.master * 0.35f - grade.tint * 0.10f
            v3[2] = grade.offset.b * 0.35f + grade.offset.master * 0.35f - grade.temperature * 0.14f + grade.tint * 0.05f
            program.setFloatsUniform("uOffset", v3)

            v3[0] = 2.0.pow(-(grade.gamma.r * 0.85 + grade.gamma.master * 0.85).coerceIn(-2.0, 2.0)).toFloat()
            v3[1] = 2.0.pow(-(grade.gamma.g * 0.85 + grade.gamma.master * 0.85).coerceIn(-2.0, 2.0)).toFloat()
            v3[2] = 2.0.pow(-(grade.gamma.b * 0.85 + grade.gamma.master * 0.85).coerceIn(-2.0, 2.0)).toFloat()
            program.setFloatsUniform("uGamma", v3)

            v4[0] = 2.0.pow(grade.exposure.coerceIn(-3f, 3f).toDouble()).toFloat()
            v4[1] = grade.contrast
            v4[2] = grade.pivot.coerceIn(0.05f, 0.95f)
            v4[3] = grade.saturation
            program.setFloatsUniform("uPrimaryParams", v4)

            v4[0] = grade.shadows; v4[1] = grade.highlights; v4[2] = grade.blacks; v4[3] = grade.whites
            program.setFloatsUniform("uToneBars", v4)

            // Log Wheels
            val ls = grade.logState
            v3[0] = (grade.logShadow.r + ls.shadow.r + grade.logShadow.master + ls.shadow.master) * 0.38f
            v3[1] = (grade.logShadow.g + ls.shadow.g + grade.logShadow.master + ls.shadow.master) * 0.38f
            v3[2] = (grade.logShadow.b + ls.shadow.b + grade.logShadow.master + ls.shadow.master) * 0.38f
            program.setFloatsUniform("uLogShadow", v3)

            v3[0] = (grade.logMidtone.r + ls.midtone.r + grade.logMidtone.master + ls.midtone.master) * 0.38f
            v3[1] = (grade.logMidtone.g + ls.midtone.g + grade.logMidtone.master + ls.midtone.master) * 0.38f
            v3[2] = (grade.logMidtone.b + ls.midtone.b + grade.logMidtone.master + ls.midtone.master) * 0.38f
            program.setFloatsUniform("uLogMidtone", v3)

            v3[0] = (grade.logHighlight.r + ls.highlight.r + grade.logHighlight.master + ls.highlight.master) * 0.38f
            v3[1] = (grade.logHighlight.g + ls.highlight.g + grade.logHighlight.master + ls.highlight.master) * 0.38f
            v3[2] = (grade.logHighlight.b + ls.highlight.b + grade.logHighlight.master + ls.highlight.master) * 0.38f
            program.setFloatsUniform("uLogHighlight", v3)

            v4[0] = 2.0.pow((ls.exposure * 0.8).toDouble()).toFloat()
            v4[1] = ls.saturation
            v4[2] = ls.shadowRange.coerceIn(0.10f, 0.48f)
            v4[3] = ls.highlightRange.coerceIn(0.52f, 0.92f)
            program.setFloatsUniform("uLogParams", v4)

            // 6 HDR Zones (fast skip flag when all neutral!)
            val hasHdr = gpuState.fillHdrBuffers(grade)
            program.setIntUniform("uHasActiveHdr", if (hasHdr) 1 else 0)
            if (hasHdr) {
                program.setFloatsUniform("uHdrRgbe", gpuState.hdrRgbeBuf)
                program.setFloatsUniform("uHdrMeta", gpuState.hdrMetaBuf)
            }

            // Curves
            program.setIntUniform("uUseRgbCurves", if (gpuState.hasRgbCurves) 1 else 0)
            program.setIntUniform("uUseHslCurves", if (gpuState.hasHslCurves) 1 else 0)
            v4[0] = grade.hueShift; v4[1] = grade.hueSatBoost; v4[2] = grade.hueLumBoost * 0.35f; v4[3] = grade.satVsSat * 0.35f
            program.setFloatsUniform("uHslExtras", v4)

            // Power Window
            val pwTypeInt = when (pwType) {
                PowerWindowType.NONE -> 0
                PowerWindowType.CIRCLE -> 1
                PowerWindowType.RECTANGLE -> 2
                PowerWindowType.LINEAR -> 3
                PowerWindowType.POLYGON, PowerWindowType.CUSTOM_MASK -> 4
            }
            program.setIntUniform("uPwType", pwTypeInt)
            if (pwTypeInt > 0) {
                val rad = Math.toRadians(-pw.rotationDeg.toDouble())
                v4[0] = pw.centerX; v4[1] = pw.centerY; v4[2] = (pw.width * 0.5f).coerceAtLeast(0.03f); v4[3] = (pw.height * 0.5f).coerceAtLeast(0.03f)
                program.setFloatsUniform("uPwGeom", v4)
                v4[0] = cos(rad).toFloat(); v4[1] = sin(rad).toFloat(); v4[2] = pw.feather.coerceIn(0.005f, 0.85f); v4[3] = if (pw.invert) 1f else 0f
                program.setFloatsUniform("uPwRotFeather", v4)
                v4[0] = 2.0.pow((pw.exposure * 0.85).toDouble()).toFloat(); v4[1] = pw.contrast; v4[2] = pw.saturation; v4[3] = pw.temperature * 0.14f
                program.setFloatsUniform("uPwGrade", v4)
            }

            // Secondary HSL Qualifier
            program.setIntUniform("uQualEnabled", if (q.enabled) 1 else 0)
            program.setIntUniform("uQualMattePreview", if (q.enabled && q.showMattePreview) 1 else 0)
            if (q.enabled) {
                val softBoost = q.edgeSoftness.coerceIn(0f, 1f) * 0.12f
                v4[0] = q.hueCenter; v4[1] = (q.hueWidth * 0.5f).coerceAtLeast(2f); v4[2] = (q.hueSoftness + softBoost * 60f).coerceAtLeast(2f); v4[3] = q.cleanBlack.coerceIn(0f, 0.85f)
                program.setFloatsUniform("uQualHue", v4)
                v4[0] = q.satMin; v4[1] = q.satMax; v4[2] = (q.satSoftness + softBoost).coerceAtLeast(0.01f); v4[3] = (1f - q.cleanWhite.coerceIn(0f, 0.85f)).coerceAtLeast(q.cleanBlack + 0.02f)
                program.setFloatsUniform("uQualSat", v4)
                v4[0] = q.lumMin; v4[1] = q.lumMax; v4[2] = (q.lumSoftness + softBoost).coerceAtLeast(0.01f); v4[3] = 0f
                program.setFloatsUniform("uQualLum", v4)
                v4[0] = q.hueShift; v4[1] = q.satAdjust; v4[2] = q.lumAdjust * 0.45f; v4[3] = q.tempAdjust * 0.14f
                program.setFloatsUniform("uQualGrade1", v4)
                v4[0] = 1f + q.gainR * 0.6f; v4[1] = 1f + q.gainG * 0.6f; v4[2] = 1f + q.gainB * 0.6f; v4[3] = q.tintAdjust * 0.10f
                program.setFloatsUniform("uQualGrade2", v4)
            }

            // Color Nodes & Spatial
            v4[0] = nodeAgg.expMul; v4[1] = nodeAgg.contrast; v4[2] = nodeAgg.saturation; v4[3] = nodeAgg.alphaGain
            program.setFloatsUniform("uNodeParams1", v4)
            v4[0] = nodeAgg.offR; v4[1] = nodeAgg.offG; v4[2] = nodeAgg.offB; v4[3] = nodeAgg.midBoost
            program.setFloatsUniform("uNodeOffset", v4)
            v4[0] = gpuState.effectiveBlur; v4[1] = gpuState.effectiveSharpen; v4[2] = nodeAgg.cstMode.toFloat(); v4[3] = nodeAgg.filmMode.toFloat()
            program.setFloatsUniform("uSpatial", v4)
            v4[0] = nodeAgg.glowAmount; v4[1] = nodeAgg.noiseReduction; v4[2] = nodeAgg.maskType.toFloat(); v4[3] = if (nodeAgg.maskInvert) 1f else 0f
            program.setFloatsUniform("uNodeFx", v4)
            v4[0] = nodeAgg.maskCenterX; v4[1] = nodeAgg.maskCenterY; v4[2] = nodeAgg.maskRadius; v4[3] = nodeAgg.maskFeather
            program.setFloatsUniform("uNodeMask", v4)

            // 3D LUT
            program.setFloatUniform("uLutSize", gpuState.currentLutSize.toFloat())
            program.setFloatUniform("uLutIntensity", if (gpuState.currentLutSize >= 2) grade.lutIntensity.coerceIn(0f, 1f) else 0f)

            // Delta Keyer / Chroma Key
            val dk = grade.deltaKeyer
            program.setIntUniform("uDeltaKeyEnabled", if (dk.enabled) 1 else 0)
            v4[0] = dk.keyColorR; v4[1] = dk.keyColorG; v4[2] = dk.keyColorB; v4[3] = if (!isExportMode && dk.mattePreview) 1f else 0f
            program.setFloatsUniform("uDeltaKeyColor", v4)
            v4[0] = dk.threshold; v4[1] = dk.softness; v4[2] = dk.spillSuppression; v4[3] = dk.despill
            program.setFloatsUniform("uDeltaKeyParams", v4)
            v4[0] = dk.edgeRefinement; v4[1] = dk.cleanBlack; v4[2] = dk.cleanWhite; v4[3] = dk.foregroundGain
            program.setFloatsUniform("uDeltaKeyParams2", v4)
            val bgModeF = when (dk.bgReplaceMode) {
                "Solid Color", "Solid" -> 1f
                "Transparent" -> if (isExportMode) 0f else 2f
                else -> 0f
            }
            val bgMul = dk.backgroundGain.coerceIn(0f, 2f)
            if (bgModeF > 0.5f && bgModeF < 1.5f) {
                v4[0] = dk.bgColorR * bgMul
                v4[1] = dk.bgColorG * bgMul
                v4[2] = dk.bgColorB * bgMul
            } else {
                v4[0] = 0.04f * bgMul; v4[1] = 0.04f * bgMul; v4[2] = 0.05f * bgMul
            }
            v4[3] = bgModeF
            program.setFloatsUniform("uDeltaKeyBg", v4)

            // Magic Mask / Subject Segmentation Matte
            val mm = grade.magicMask
            val mmTrackedOffset = resolveMagicMaskTrackedOffset(grade, timeMs)
            v4[0] = if (mm.enabled) 1f else 0f
            v4[1] = if (!isExportMode && mm.showOverlay) 1f else 0f
            v4[2] = if (mm.isolateSubject) 1f else 0f
            v4[3] = mm.backgroundDim.coerceIn(0f, 1f)
            program.setFloatsUniform("uMagicMaskParams", v4)
            v4[0] = if (mm.invert) 1f else 0f
            v4[1] = if (activeMatte != null) 1f else 0f
            v4[2] = mmTrackedOffset.first
            v4[3] = mmTrackedOffset.second
            program.setFloatsUniform("uMagicMaskParams2", v4)

            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

            if (recordTelemetry) {
                val elapsedMs = (System.nanoTime() - tStartNs) / 1_000_000f
                ColorTelemetryCollector.recordFrame(
                    renderTimeMs = elapsedMs,
                    gpuTimeMs = elapsedMs,
                    inputLatencyMs = elapsedMs,
                    supersededRequests = 0L,
                    previewWidth = frameWidth,
                    previewHeight = frameHeight,
                    renderScale = 1f,
                    isInteractive = false,
                    thermalLevel = ThermalLevel.NOMINAL,
                    backend = "Media3 GL (Playback)",
                    uploadedCurves = flags.curvesDirty,
                    uploadedLut = flags.lutDirty
                )
            }
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun release() {
        super.release()
        runCatching { glProgram?.delete() }
        val ids = intArrayOf(curvesTexId, lutTexId, magicMaskTexId).filter { it != 0 }.toIntArray()
        if (ids.isNotEmpty()) {
            runCatching { GLES20.glDeleteTextures(ids.size, ids, 0) }
        }
        curvesTexId = 0
        lutTexId = 0
        magicMaskTexId = 0
        uploadedMagicMaskVersion = -1
    }

    private fun createTexture2D(): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return id
    }

    private fun uploadCurvesTexture() {
        if (curvesTexId == 0) return
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, curvesTexId)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D,
            0,
            GLES20.GL_RGBA,
            256,
            3,
            0,
            GLES20.GL_RGBA,
            GLES20.GL_UNSIGNED_BYTE,
            gpuState.curvesDirectBuffer
        )
    }

    private fun uploadDummyLut() {
        if (lutTexId == 0) return
        val buf = ByteBuffer.allocateDirect(4).apply {
            put(byteArrayOf(0, 0, 0, 255.toByte()))
            position(0)
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexId)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 1, 1, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
    }

    private fun uploadDummyMagicMask() {
        if (magicMaskTexId == 0) return
        val buf = ByteBuffer.allocateDirect(4).apply {
            put(byteArrayOf(255.toByte(), 255.toByte(), 255.toByte(), 255.toByte()))
            position(0)
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, magicMaskTexId)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 1, 1, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
    }

    private fun uploadMagicMaskTexture(matte: MagicMaskMatte) {
        if (magicMaskTexId == 0) return
        val bytes = matte.packRgbaBytes()
        val buf = ByteBuffer.allocateDirect(bytes.size).apply {
            put(bytes)
            position(0)
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, magicMaskTexId)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, matte.width, matte.height, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
    }

    private fun uploadLutTexture(lut: CubeLut3D) {
        if (lutTexId == 0) return
        val bytes = lut.toPacked2DRgbaBytes()
        val buf = ByteBuffer.allocateDirect(bytes.size).apply {
            put(bytes)
            position(0)
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexId)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, lut.size * lut.size, lut.size, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
    }

    companion object {
        private const val TAG = "RKeidtColorGlEffect"
    }
}

internal fun resolveMagicMaskTrackedOffset(grade: ColorGradeState, timeMs: Long): Pair<Float, Float> {
    val kfs = grade.tracker.keyframes
    if (kfs.size < 2 || !grade.magicMask.trackingEnabled) return 0f to 0f
    val sorted = kfs.sortedBy { it.timeMs }
    val base = sorted.first()
    val curr = when {
        timeMs <= sorted.first().timeMs -> sorted.first()
        timeMs >= sorted.last().timeMs -> sorted.last()
        else -> {
            var idx = 0
            while (idx < sorted.lastIndex - 1 && sorted[idx + 1].timeMs < timeMs) idx++
            val a = sorted[idx]
            val b = sorted[idx + 1]
            val span = (b.timeMs - a.timeMs).coerceAtLeast(1L).toFloat()
            val t = ((timeMs - a.timeMs) / span).coerceIn(0f, 1f)
            com.example.model.PowerWindowKeyframe(
                timeMs = timeMs,
                centerX = a.centerX + (b.centerX - a.centerX) * t,
                centerY = a.centerY + (b.centerY - a.centerY) * t
            )
        }
    }
    return (curr.centerX - base.centerX) to (curr.centerY - base.centerY)
}
