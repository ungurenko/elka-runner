package com.ungurenko.elkarunner;

final class Shaders {
    private Shaders() {}

    // Film look: filmic curve, saturation, gentle contrast and cool-shadow / warm-highlight split.
    private static final String LOOK =
            "vec3 elkaLook(vec3 c) {\n" +
            "  c = max(c, vec3(0.0)) * 0.90;\n" +
            "  c = (c * (2.51 * c + 0.03)) / (c * (2.43 * c + 0.59) + 0.14);\n" +
            "  c = clamp(c, 0.0, 1.0);\n" +
            "  float l = dot(c, vec3(0.2126, 0.7152, 0.0722));\n" +
            "  c = mix(vec3(l), c, 1.14);\n" +
            "  c = clamp((c - 0.5) * 1.05 + 0.5, 0.0, 1.0);\n" +
            "  c *= mix(vec3(0.94, 0.97, 1.06), vec3(1.03, 1.00, 0.96), smoothstep(0.12, 0.85, l));\n" +
            "  return clamp(c, 0.0, 1.0);\n" +
            "}\n";

    private static final String SKY_GRADE =
            "vec3 elkaSky(vec3 c) {\n" +
            "  float l = dot(c, vec3(0.2126, 0.7152, 0.0722));\n" +
            "  c = mix(vec3(l), c, 1.08);\n" +
            "  c = mix(c, c * c * (3.0 - 2.0 * c), 0.10);\n" +
            "  c *= vec3(1.02, 1.00, 0.99);\n" +
            "  return clamp(c, 0.0, 1.0);\n" +
            "}\n";

    static final String WORLD_VS =
            "uniform mat4 uMVP;\n" +
            "uniform mat4 uModel;\n" +
            "uniform vec3 uCamPos;\n" +
            "uniform vec3 uLightDir;\n" +
            "uniform vec3 uSunColor;\n" +
            "uniform vec3 uSkyColor;\n" +
            "uniform vec3 uGroundColor;\n" +
            "uniform vec2 uFogRange;\n" +
            "uniform vec3 uFogColor;\n" +
            "uniform vec3 uFogSunColor;\n" +
            "attribute vec3 aPos;\n" +
            "attribute vec3 aNormal;\n" +
            "attribute vec4 aColor;\n" +
            "varying vec3 vWorld;\n" +
            "varying vec3 vNormal;\n" +
            "varying vec3 vLight;\n" +
            "varying vec3 vBase;\n" +
            "varying vec3 vFogColor;\n" +
            "varying float vFog;\n" +
            "varying float vDist;\n" +
            "varying float vGloss;\n" +
            "void main() {\n" +
            "  vec4 wp = uModel * vec4(aPos, 1.0);\n" +
            "  vWorld = wp.xyz;\n" +
            "  vec3 n = normalize(mat3(uModel[0].xyz, uModel[1].xyz, uModel[2].xyz) * aNormal);\n" +
            "  vNormal = n;\n" +
            "  vec3 L = uLightDir;\n" +
            "  float ndl = max(dot(n, L), 0.0);\n" +
            "  vec3 amb = mix(uGroundColor, uSkyColor, n.y * 0.5 + 0.5);\n" +
            "  vLight = amb + uSunColor * ndl;\n" +
            "  vBase = aColor.rgb;\n" +
            "  vGloss = aColor.a;\n" +
            "  float dist = distance(wp.xyz, uCamPos);\n" +
            "  vDist = dist;\n" +
            "  vFog = smoothstep(uFogRange.x, uFogRange.y, dist);\n" +
            "  vec3 vdir = normalize(wp.xyz - uCamPos);\n" +
            "  float ts = max(dot(vdir, L), 0.0);\n" +
            "  vFogColor = mix(uFogColor, uFogSunColor, ts * ts);\n" +
            "  gl_Position = uMVP * wp;\n" +
            "}\n";

    static final String WORLD_FS =
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
            "precision highp float;\n" +
            "#else\n" +
            "precision mediump float;\n" +
            "#endif\n" +
            "varying vec3 vWorld;\n" +
            "varying vec3 vNormal;\n" +
            "varying vec3 vLight;\n" +
            "varying vec3 vBase;\n" +
            "varying vec3 vFogColor;\n" +
            "varying float vFog;\n" +
            "varying float vDist;\n" +
            "varying float vGloss;\n" +
            "uniform vec3 uCamPos;\n" +
            "uniform vec3 uLightDir;\n" +
            "uniform vec3 uSunColor;\n" +
            "uniform vec3 uRimColor;\n" +
            "uniform vec4 uTint;\n" +
            "uniform float uTime;\n" +
            "uniform sampler2D uSnowTex;\n" +
            LOOK +
            "void main() {\n" +
            "  vec3 N = normalize(vNormal);\n" +
            "  vec3 V = normalize(uCamPos - vWorld);\n" +
            "  vec3 L = uLightDir;\n" +
            "  vec3 base = vBase * uTint.rgb;\n" +
            "  float gloss = clamp(vGloss * uTint.a, 0.0, 1.0);\n" +
            "  float avg = dot(base, vec3(0.3333));\n" +
            "  float mn = min(base.r, min(base.g, base.b));\n" +
            "  float mx = max(base.r, max(base.g, base.b));\n" +
            "  float snow = smoothstep(0.55, 0.78, avg)\n" +
            "          * smoothstep(0.68, 0.82, mn / max(mx, 0.001))\n" +
            "          * smoothstep(0.08, 0.16, gloss)\n" +
            "          * (1.0 - smoothstep(0.50, 0.68, gloss));\n" +
            "  vec4 sd = texture2D(uSnowTex, vWorld.xz * 0.095);\n" +
            "  vec4 sd2 = texture2D(uSnowTex, vWorld.xz * 0.037 + vec2(0.37, 0.61));\n" +
            "  vec4 det = mix(sd, sd2, 0.45);\n" +
            "  base *= 1.0 + snow * ((det.r - 0.5) * 0.16);\n" +
            "  if (snow > 0.01) {\n" +
            "    N = normalize(N + vec3((det.g - 0.5) * 0.50, 0.0, (det.b - 0.5) * 0.50) * snow);\n" +
            "  }\n" +
            "  float ndl = max(dot(N, L), 0.0);\n" +
            "  float wrap = clamp(ndl * 0.72 + 0.28, 0.0, 1.0);\n" +
            "  wrap = wrap * wrap * (3.0 - 2.0 * wrap);\n" +
            "  vec3 snowBase = vec3(0.898, 0.910, 0.949);\n" +
            "  vec3 snowShadow = vec3(0.647, 0.710, 0.859);\n" +
            "  vec3 snowLit = vec3(1.000, 0.941, 0.867);\n" +
            "  vec3 snowCol = base * mix(snowShadow, snowLit, wrap) / snowBase;\n" +
            "  vec3 col = mix(base * vLight, snowCol, snow);\n" +
            "  float gold = smoothstep(0.65, 0.80, base.r) * smoothstep(0.55, 0.70, base.g)\n" +
            "          * (1.0 - smoothstep(0.38, 0.55, base.b));\n" +
            "  col += base * gold * 0.55;\n" +
            "  vec3 H = normalize(L + V);\n" +
            "  float ndh = max(dot(N, H), 0.0);\n" +
            "  float s2 = ndh * ndh;\n" +
            "  float s4 = s2 * s2;\n" +
            "  float s8 = s4 * s4;\n" +
            "  float s16 = s8 * s8;\n" +
            "  float s32 = s16 * s16;\n" +
            "  float specSharp = mix(s8, s32, gloss);\n" +
            "  float specSoft = mix(s4, s8, clamp(gloss * 2.5, 0.0, 1.0));\n" +
            "  float spec = mix(specSharp, specSoft, snow);\n" +
            "  float specAmt = gloss * gloss * (1.0 + 0.8 * gloss);\n" +
            "  specAmt = mix(specAmt, 0.042, snow);\n" +
            "  col += uSunColor * spec * specAmt * (0.35 + 0.65 * ndl);\n" +
            "  if (snow > 0.01) {\n" +
            "    vec3 p = vWorld * 46.0;\n" +
            "    vec3 q = floor(p);\n" +
            "    vec2 f = fract(p).xz - 0.5;\n" +
            "    float h = fract(q.x * 0.1031 + q.y * 0.1733 + q.z * 0.2571);\n" +
            "    h = fract(h * (h + 33.33) * 17.17);\n" +
            "    float tw = 0.5 + 0.5 * sin(uTime * 2.6 + h * 6.2831 + q.x * 1.7 + q.z * 2.3);\n" +
            "    float cell = smoothstep(0.42, 0.08, length(f));\n" +
            "    float glint = step(0.995, h) * cell * smoothstep(0.45, 1.0, tw);\n" +
            "    float nearFade = 1.0 - smoothstep(14.0, 34.0, vDist);\n" +
            "    col += vec3(1.0, 0.94, 0.84) * glint * nearFade * snow * (0.45 + 0.55 * ndh) * 1.25;\n" +
            "  }\n" +
            "  float fres = 1.0 - max(dot(N, V), 0.0);\n" +
            "  float rim = fres * fres * (0.4 + 0.6 * ndl);\n" +
            "  col += uRimColor * rim * (0.18 + 0.38 * gloss) * (1.0 - 0.65 * snow);\n" +
            "  col = mix(col, vFogColor, vFog);\n" +
            "  gl_FragColor = vec4(elkaLook(col), 1.0);\n" +
            "}\n";

    static final String FLAT_VS =
            "uniform mat4 uMVP;\n" +
            "attribute vec3 aPos;\n" +
            "attribute vec4 aColor;\n" +
            "varying vec4 vColor;\n" +
            "void main() {\n" +
            "  vColor = aColor;\n" +
            "  gl_Position = uMVP * vec4(aPos, 1.0);\n" +
            "}\n";

    static final String FLAT_FS =
            "precision mediump float;\n" +
            "uniform vec4 uColor;\n" +
            "varying vec4 vColor;\n" +
            "void main() {\n" +
            "  gl_FragColor = vec4(uColor.rgb * vColor.rgb, uColor.a * vColor.a);\n" +
            "}\n";

    static final String TEX_VS =
            "uniform mat4 uMVP;\n" +
            "attribute vec3 aPos;\n" +
            "attribute vec2 aUV;\n" +
            "varying vec2 vUV;\n" +
            "void main() {\n" +
            "  vUV = aUV;\n" +
            "  gl_Position = uMVP * vec4(aPos, 1.0);\n" +
            "}\n";

    static final String TEX_FS =
            "precision mediump float;\n" +
            "uniform sampler2D uTex;\n" +
            "uniform vec4 uTint;\n" +
            "uniform float uGrade;\n" +
            "varying vec2 vUV;\n" +
            SKY_GRADE +
            "void main() {\n" +
            "  vec4 c = texture2D(uTex, vUV);\n" +
            "  vec3 rgb = c.rgb * uTint.rgb;\n" +
            "  if (uGrade > 0.5) rgb = elkaSky(rgb);\n" +
            "  gl_FragColor = vec4(rgb, c.a * uTint.a);\n" +
            "}\n";

    static final String SNOW_VS =
            "uniform mat4 uVP;\n" +
            "uniform vec3 uCamPos;\n" +
            "uniform float uTime;\n" +
            "uniform float uPointScale;\n" +
            "uniform float uBox;\n" +
            "attribute vec3 aPos;\n" +
            "varying float vAlpha;\n" +
            "void main() {\n" +
            "  float speed = 1.5 + aPos.y * 2.0;\n" +
            "  vec3 drift = vec3(0.5 + sin(uTime * 0.6 + aPos.x * 31.0) * 0.5, -speed, cos(uTime * 0.45 + aPos.z * 27.0) * 0.5);\n" +
            "  vec3 p = aPos * uBox + drift * uTime;\n" +
            "  vec3 center = uCamPos + vec3(0.0, 3.0, 0.0);\n" +
            "  p = mod(p - center + uBox * 0.5, vec3(uBox)) - vec3(uBox * 0.5) + center;\n" +
            "  vec4 vp = uVP * vec4(p, 1.0);\n" +
            "  gl_Position = vp;\n" +
            "  float dist = max(vp.w, 0.6);\n" +
            "  gl_PointSize = clamp((0.06 + aPos.x * 0.07) * uPointScale / dist, 1.0, 22.0);\n" +
            "  vAlpha = smoothstep(0.6, 3.0, vp.w) * (0.55 + 0.40 * aPos.z);\n" +
            "}\n";

    static final String SNOW_FS =
            "precision mediump float;\n" +
            "uniform sampler2D uPointTex;\n" +
            "varying float vAlpha;\n" +
            "void main() {\n" +
            "  float a = texture2D(uPointTex, gl_PointCoord).a;\n" +
            "  gl_FragColor = vec4(1.0, 1.0, 1.0, a * vAlpha);\n" +
            "}\n";

    static final String LIGHTS_VS =
            "uniform mat4 uMVP;\n" +
            "uniform float uTime;\n" +
            "uniform float uPointScale;\n" +
            "attribute vec3 aPos;\n" +
            "attribute vec4 aColor;\n" +
            "varying vec4 vColor;\n" +
            "void main() {\n" +
            "  vec4 p = uMVP * vec4(aPos, 1.0);\n" +
            "  gl_Position = p;\n" +
            "  float tw = 0.62 + 0.38 * sin(uTime * 2.4 + aColor.a * 6.2831);\n" +
            "  vColor = vec4(aColor.rgb * (0.65 + 0.85 * tw), 1.0);\n" +
            "  float sizeW = 0.15 + 0.07 * tw;\n" +
            "  gl_PointSize = clamp(sizeW * uPointScale / max(p.w, 1.0), 2.0, 48.0);\n" +
            "}\n";

    static final String LIGHTS_FS =
            "precision mediump float;\n" +
            "uniform sampler2D uPointTex;\n" +
            "varying vec4 vColor;\n" +
            "void main() {\n" +
            "  float a = texture2D(uPointTex, gl_PointCoord).a;\n" +
            "  gl_FragColor = vec4(vColor.rgb, a);\n" +
            "}\n";

    static final String POWDER_VS =
            "uniform mat4 uVP;\n" +
            "uniform float uPointScale;\n" +
            "attribute vec3 aPos;\n" +
            "attribute vec2 aInfo;\n" +
            "varying float vAlpha;\n" +
            "void main() {\n" +
            "  vec4 p = uVP * vec4(aPos, 1.0);\n" +
            "  gl_Position = p;\n" +
            "  gl_PointSize = clamp(aInfo.x * uPointScale / max(p.w, 0.8), 1.0, 72.0);\n" +
            "  vAlpha = aInfo.y;\n" +
            "}\n";

    static final String POWDER_FS =
            "precision mediump float;\n" +
            "uniform sampler2D uPointTex;\n" +
            "varying float vAlpha;\n" +
            "void main() {\n" +
            "  float a = texture2D(uPointTex, gl_PointCoord).a;\n" +
            "  gl_FragColor = vec4(1.0, 0.97, 0.94, a * vAlpha);\n" +
            "}\n";
}
