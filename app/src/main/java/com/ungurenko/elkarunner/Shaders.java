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
            "  c *= mix(vec3(0.93, 0.97, 1.08), vec3(1.02, 1.00, 0.975), smoothstep(0.12, 0.85, l));\n" +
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

    // Same quartic as Course.Link.displacement, including a flat tangent at both ends.
    private static final String CURVE =
            "uniform vec3 uCurve;\n" +
            "float bend(float z) {\n" +
            "  float t=clamp((uCurve.x-z)*uCurve.y,0.,1.);\n" +
            "  float a=4.*t*(1.-t);\n" +
            "  return uCurve.z*a*a;\n" +
            "}\n";

    static final String WORLD_VS = CURVE +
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
            "  wp.x += bend(aPos.z);\n" +
            "  vWorld = wp.xyz;\n" +
            "  vec3 n = normalize(mat3(uModel[0].xyz, uModel[1].xyz, uModel[2].xyz) * aNormal);\n" +
            "  n.z += n.x * .5 * (bend(aPos.z-1.) - bend(aPos.z+1.));\n" +
            "  n = normalize(n);\n" +
            "  vNormal = n;\n" +
            "  vec3 L = uLightDir;\n" +
            "  float ndl = max(dot(n, L), 0.0);\n" +
            "  vec3 amb = mix(uGroundColor, uSkyColor, n.y * 0.5 + 0.5);\n" +
            "  vLight = amb + uSunColor * ndl;\n" +
            "  vLight += uSkyColor * 0.16;\n" +
            "  vBase = aColor.rgb;\n" +
            "  vGloss = aColor.a;\n" +
            "  float dist = distance(wp.xyz, uCamPos);\n" +
            "  vDist = dist;\n" +
            "  vFog = smoothstep(uFogRange.x, uFogRange.y, dist);\n" +
            "  vec3 vdir = normalize(wp.xyz - uCamPos);\n" +
            "  float ts = max(dot(vdir, L), 0.0);\n" +
            "  vFogColor = mix(uFogColor, uFogSunColor, pow(ts, 8.0));\n" +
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
            "uniform sampler2D uFacade;\n" +
            "uniform bool uTextured;\n" +
            "uniform sampler2D uPiste;\n" +
            "uniform sampler2D uSnowTex;\n" +
            LOOK +
            "void main() {\n" +
            "  vec3 N = normalize(vNormal);\n" +
            "  vec3 V = normalize(uCamPos - vWorld);\n" +
            "  vec3 L = uLightDir;\n" +
            "  if (uTextured) {\n" +
            "    vec3 paint = texture2D(uFacade, vBase.xy).rgb;\n" +
            "    float lamp = smoothstep(.72,.97,paint.r) * smoothstep(.49,.76,paint.g) * (1.-smoothstep(.42,.85,paint.b));\n" +
            "    vec3 lit = paint * paint * (.46 + .64*vLight) + lamp * paint * vec3(1.3,.74,.15);\n" +
            "    gl_FragColor = vec4(elkaLook(mix(lit, vFogColor, vFog)), 1.);\n" +
            "    return;\n" +
            "  }\n" +
            "  vec3 base = vBase * uTint.rgb;\n" +
            "  float gloss = clamp((vGloss < -1.0 ? .18 : abs(vGloss)) * abs(uTint.a), 0.0, 1.0);\n" +
            "  float avg = dot(base, vec3(0.3333));\n" +
            "  float mn = min(base.r, min(base.g, base.b));\n" +
            "  float mx = max(base.r, max(base.g, base.b));\n" +
            "  float snow = smoothstep(0.55, 0.78, avg)\n" +
            "          * smoothstep(0.68, 0.82, mn / max(mx, 0.001))\n" +
            "          * smoothstep(0.08, 0.16, gloss)\n" +
            "          * (1.0 - smoothstep(0.50, 0.68, gloss));\n" +
            "  if (vGloss < -1.0) snow = 1.0;\n" +
            "  vec4 sd = texture2D(uSnowTex, vWorld.xz * 0.095);\n" +
            "  vec4 sd2 = texture2D(uSnowTex, vWorld.xz * 0.037 + vec2(0.37, 0.61));\n" +
            "  vec4 det = mix(sd, sd2, 0.45);\n" +
            "  base *= 1.0 + snow * ((det.r - 0.5) * 0.16);\n" +
            "  if (snow > 0.01) {\n" +
            "    N = normalize(N + vec3((det.g - 0.5) * 0.105, 0.0, (det.b - 0.5) * 0.105) * snow);\n" +
            "  }\n" +
            "  float ndl = max(dot(N, L), 0.0);\n" +
            "  // Blue skylight with peach pools of sunlight on wind-sculpted snow.\n" +
            "  float wrap = smoothstep(0.12, 0.57, ndl + (sd2.r - .5) * .07);\n" +
            "  vec3 snowShadow = vec3(.31, .46, .94);\n" +
            "  vec3 snowLit = vec3(2.15, 1.12, .74);\n" +
            "  float path = max(dot(normalize(-V.xz + vec2(.0001)), normalize(L.xz)), 0.0);\n" +
            "  float sheen = pow(path, 38.0) * smoothstep(.08,.38,ndl) * smoothstep(.55,.93,N.y);\n" +
            "  vec3 snowCol = base * mix(snowShadow, snowLit, wrap);\n" +
            "  snowCol += vec3(1.65,.78,.26) * sheen * (.55 + sd.r);\n" +
            "  if (vGloss < 0.0) {\n" +
            "    float localX = vGloss < -1.0 ? -64.0-vGloss : vWorld.x;\n" +
            "    vec3 press = texture2D(uPiste, vec2(localX,vWorld.z) * vec2(.03125,.015625) + .5).rgb - .5;\n" +
            "    float edge = smoothstep(11.4,14.6,abs(localX) + sd2.r);\n" +
            "    float proximity = 1.0 - smoothstep(13.0,41.0,vDist);\n" +
            "    float rake = press.r * (.19 + .24*sd.r) * proximity;\n" +
            "    float cut = press.g * (1.0 - smoothstep(20.0,62.0,vDist));\n" +
            "    snowCol *= 1.0 + (1.0-edge) * (rake + cut * vec3(1.05,.78,.42)) + press.b * proximity * .19;\n" +
            "    snowCol += vec3(.12,.13,.15) * edge * sd.r;\n" +
            "  }\n" +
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
            "  if (snow > 0.01 && vDist < 34.0) {\n" +
            "    vec3 p = vWorld * 46.0;\n" +
            "    vec3 q = floor(p);\n" +
            "    vec2 f = fract(p).xz - 0.5;\n" +
            "    float h = fract(q.x * 0.1031 + q.y * 0.1733 + q.z * 0.2571);\n" +
            "    h = fract(h * (h + 33.33) * 17.17);\n" +
            "    float tw = 0.5 + 0.5 * sin(uTime * 2.6 + h * 6.2831 + q.x * 1.7 + q.z * 2.3);\n" +
            "    float cell = 1.0 - smoothstep(0.08, 0.42, length(f));\n" +
            "    float glint = step(0.995, h) * cell * smoothstep(0.45, 1.0, tw);\n" +
            "    float nearFade = 1.0 - smoothstep(14.0, 34.0, vDist);\n" +
            "    col += vec3(1.0, 0.94, 0.84) * glint * nearFade * snow * (0.45 + 0.55 * ndh) * 1.25;\n" +
            "  }\n" +
            "  float fres = 1.0 - max(dot(N, V), 0.0);\n" +
            "  float rimBase = fres * fres;\n" +
            "  float rimWarm = rimBase * smoothstep(-.25,.32,dot(N,L));\n" +
            "  float rimCool = rimBase * (0.55 + 0.45 * (1.0 - ndl));\n" +
            "  vec3 rimCol = uRimColor * rimWarm * 0.85 + vec3(0.38, 0.52, 0.92) * rimCool * 0.35;\n" +
            "  col += rimCol * (0.46 + 0.56 * gloss) * (1.0 - 0.62 * snow);\n" +
            "  if (vGloss > 0.995) col = base * vec3(3.2, 1.95, 0.72) + vec3(0.55,0.25,0.06)*s32;\n" +
            "  if (uTint.a < 0.0 && vGloss < -1.0) {\n" +
            "    float ice = smoothstep(.18,.56,base.b-base.r);\n" +
            "    vec2 uv = vWorld.xz*.119 + det.gb*.04;\n" +
            "    float rift = abs(fract(uv.x+.39*uv.y+.23*abs(fract(uv.y*.8)-.5))-.5);\n" +
            "    float split = abs(fract(uv.y-.64*uv.x+.18*abs(fract(uv.x)-.5))-.5);\n" +
            "    float lines = (1.-smoothstep(.001,.008,min(rift,split))) * smoothstep(.42,.64,sd.r);\n" +
            "    vec3 lake = mix(vec3(.048,.22,.46),vec3(.39,.92,1.3),fres+.23*det.r);\n" +
            "    lake += vec3(.38,.78,1.)*lines + vec3(1.,.51,.29)*sheen;\n" +
            "    col = mix(col,lake,ice*.88);\n" +
            "  }\n" +
            "  col = mix(col, vFogColor, vFog);\n" +
            "  float scatter = max(0.0, dot(-V,L));\n" +
            "  scatter *= scatter; scatter *= scatter; scatter *= scatter;\n" +
            "  float veil = scatter * scatter * smoothstep(5.0, 62.0, vDist);\n" +
            "  gl_FragColor = vec4(elkaLook(col) + vec3(.24,.105,.032) * veil, 1.0);\n" +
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

    // ---- Layered sunset backdrop ----
    // All backdrop passes are full-screen quads; the fragment shader rebuilds the
    // world view ray from the camera basis, then maps it onto a cylindrical panorama.

    static final String BG_VS =
            "attribute vec3 aPos;\n" +
            "attribute vec2 aUV;\n" +
            "varying vec2 vNdc;\n" +
            "varying vec2 vUV;\n" +
            "void main() {\n" +
            "  vNdc = aPos.xy;\n" +
            "  vUV = aUV;\n" +
            "  gl_Position = vec4(aPos.xy, 1.0, 1.0);\n" +
            "}\n";

    static final String BG_SKY_FS =
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
            "precision highp float;\n" +
            "#else\n" +
            "precision mediump float;\n" +
            "#endif\n" +
            "varying vec2 vNdc;\n" +
            "uniform vec3 uRayC;\n" +
            "uniform vec3 uRayR;\n" +
            "uniform vec3 uRayU;\n" +
            "uniform vec3 uBgRight;\n" +
            "uniform vec3 uBgFwd;\n" +
            "uniform vec3 uSunLocal;\n" +
            "uniform float uTime;\n" +
            "uniform sampler2D uCloudTex;\n" +
            "void main() {\n" +
            "  vec3 d = normalize(uRayC + uRayR * vNdc.x + uRayU * vNdc.y);\n" +
            "  vec3 dl = vec3(dot(d, uBgRight), d.y, dot(d, uBgFwd));\n" +
            "  float az = atan(dl.x, dl.z);\n" +
            "  float elev = asin(clamp(dl.y, -1.0, 1.0));\n" +
            "  float sunAz = atan(uSunLocal.x, uSunLocal.z);\n" +
            "  float dAz = az - sunAz;\n" +
            "  dAz = atan(sin(dAz), cos(dAz));\n" +
            "  float sunWide = exp(-(dAz * dAz) / (2.0 * 0.51 * 0.51));\n" +
            "  vec3 hor = mix(vec3(0.91, 0.48, 0.58), vec3(1.00, 0.53, 0.24), sunWide);\n" +
            "  vec3 mid = mix(vec3(0.38, 0.36, 0.69), vec3(0.92, 0.39, 0.46), sunWide);\n" +
            "  vec3 zen = mix(vec3(0.09, 0.18, 0.40), vec3(0.24, 0.23, 0.52), sunWide);\n" +
            "  float u = clamp(elev / 0.34, -0.2, 1.4);\n" +
            "  vec3 col = mix(hor, mid, smoothstep(0.0, 0.62, u));\n" +
            "  col = mix(col, zen, smoothstep(0.48, 1.15, u));\n" +
            // Slow sky clouds: two drifting samples of a seamless strip.
            "  float cu = 0.5 + az / 3.14159265;\n" +
            "  float cv = (0.2967 - elev) / 0.3665;\n" +
            "  float cEdge = smoothstep(-0.04, 0.10, cv) * (1.0 - smoothstep(0.90, 1.04, cv));\n" +
            "  vec3 c1 = texture2D(uCloudTex, vec2(cu + uTime * 0.0030, cv)).rgb;\n" +
            "  float a1 = smoothstep(0.22, 0.62, max(c1.r, max(c1.g, c1.b)));\n" +
            "  vec3 c2 = texture2D(uCloudTex, vec2(0.5 - az / 3.14159265 * 0.72 + 0.23 - uTime * 0.0017, cv * 0.9 + 0.06)).rgb;\n" +
            "  float a2 = smoothstep(0.24, 0.64, max(c2.r, max(c2.g, c2.b)));\n" +
            "  col = mix(col, c1 * 1.00, clamp(a1 * 0.36 * cEdge, 0.0, 0.74));\n" +
            "  col = mix(col, c2 * 0.94, clamp(a2 * 0.19 * cEdge, 0.0, 0.50));\n" +
            // Soft glow and disc of the setting sun.
            "  float ang = acos(clamp(dot(dl, uSunLocal), -1.0, 1.0));\n" +
            "  float core = 1.0 - smoothstep(0.021, 0.024, ang);\n" +
            "  float g1 = exp(-(ang * ang) / (2.0 * 0.055 * 0.055));\n" +
            "  float g2 = exp(-(ang * ang) / (2.0 * 0.20 * 0.20));\n" +
            "  float g3 = exp(-(ang * ang) / (2.0 * 0.50 * 0.50));\n" +
            "  float band = exp(-(ang * ang) / (2.0 * 0.75 * 0.75)) * exp(-max(elev, 0.0) * 2.2);\n" +
            "  col += vec3(1.00, 0.94, 0.80) * core * 1.35;\n" +
            "  col += vec3(1.00, 0.67, 0.32) * g1 * 0.13;\n" +
            "  col += vec3(1.00, 0.65, 0.44) * g2 * 0.14;\n" +
            "  col += vec3(1.00, 0.56, 0.40) * (g3 * 0.11 + band * 0.12);\n" +
            "  gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);\n" +
            "}\n";

    static final String BG_LAYER_FS =
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
            "precision highp float;\n" +
            "#else\n" +
            "precision mediump float;\n" +
            "#endif\n" +
            "varying vec2 vNdc;\n" +
            "uniform vec3 uRayC;\n" +
            "uniform vec3 uRayR;\n" +
            "uniform vec3 uRayU;\n" +
            "uniform vec3 uBgRight;\n" +
            "uniform vec3 uBgFwd;\n" +
            "uniform vec2 uParallax;\n" +
            "uniform float uRadius;\n" +
            "uniform float uArc;\n" +
            "uniform vec2 uElev;\n" +
            "uniform sampler2D uTex;\n" +
            "uniform vec4 uGrade;\n" +   // saturation, contrast, brightness, mip bias
            "uniform vec4 uHaze;\n" +    // base haze, low-altitude haze, sun warmth, alpha
            "uniform vec4 uFade;\n" +    // lowStart, lowEnd, bottom fade, horizontal edge fade
            "uniform vec3 uHazeCool;\n" +
            "uniform vec3 uHazeWarm;\n" +
            "uniform float uSunAz;\n" +
            "void main() {\n" +
            "  vec3 d = normalize(uRayC + uRayR * vNdc.x + uRayU * vNdc.y);\n" +
            "  vec3 dl = vec3(dot(d, uBgRight), d.y, dot(d, uBgFwd));\n" +
            "  float az = atan(dl.x, dl.z) + uParallax.x / uRadius;\n" +
            "  float elev = asin(clamp(dl.y, -1.0, 1.0)) + uParallax.y / uRadius;\n" +
            "  vec2 uv = vec2(0.5 + az / uArc, (uElev.y - elev) / (uElev.y - uElev.x));\n" +
            "  float edge = smoothstep(0.0, uFade.w, uv.x) * (1.0 - smoothstep(1.0 - uFade.w, 1.0, uv.x));\n" +
            "  float bottom = 1.0 - smoothstep(1.0 - uFade.z, 1.0, uv.y);\n" +
            "  vec4 tex = texture2D(uTex, clamp(uv, 0.0, 1.0), uGrade.w);\n" +
            "  vec3 rgb = tex.rgb;\n" +
            // Per-plane contrast, saturation and brightness (far planes: lower detail, lifted).
            "  float l = dot(rgb, vec3(0.2126, 0.7152, 0.0722));\n" +
            "  rgb = mix(vec3(l), rgb, uGrade.x);\n" +
            "  rgb = max((rgb - 0.5) * uGrade.y + 0.5, 0.0) * uGrade.z;\n" +
            // Atmospheric perspective: more haze toward the base of every plane.
            "  float low = smoothstep(uFade.x, uFade.y, uv.y);\n" +
            "  float haze = clamp(uHaze.x + uHaze.y * low, 0.0, 0.92);\n" +
            "  float dAz = az - uSunAz;\n" +
            "  dAz = atan(sin(dAz), cos(dAz));\n" +
            "  float sunProx = exp(-(dAz * dAz) / (2.0 * 0.62 * 0.62));\n" +
            "  vec3 hz = mix(uHazeCool, uHazeWarm, sunProx * uHaze.z);\n" +
            "  rgb = mix(rgb, hz, haze);\n" +
            "  float a = tex.a * edge * bottom * uHaze.w;\n" +
            "  if (a < 0.004) a = 0.0;\n" +
            "  gl_FragColor = vec4(rgb, a);\n" +
            "}\n";

    static final String BG_CLOUD_FS =
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
            "precision highp float;\n" +
            "#else\n" +
            "precision mediump float;\n" +
            "#endif\n" +
            "varying vec2 vNdc;\n" +
            "uniform vec3 uRayC;\n" +
            "uniform vec3 uRayR;\n" +
            "uniform vec3 uRayU;\n" +
            "uniform vec3 uBgRight;\n" +
            "uniform vec3 uBgFwd;\n" +
            "uniform vec2 uParallax;\n" +
            "uniform float uRadius;\n" +
            "uniform float uArc;\n" +
            "uniform vec2 uElev;\n" +
            "uniform sampler2D uTex;\n" +
            "uniform vec4 uParams;\n" +   // drift, opacity, luma low, luma high
            "uniform vec3 uTint;\n" +
            "void main() {\n" +
            "  vec3 d = normalize(uRayC + uRayR * vNdc.x + uRayU * vNdc.y);\n" +
            "  vec3 dl = vec3(dot(d, uBgRight), d.y, dot(d, uBgFwd));\n" +
            "  float az = atan(dl.x, dl.z) + uParallax.x / uRadius;\n" +
            "  float elev = asin(clamp(dl.y, -1.0, 1.0)) + uParallax.y / uRadius;\n" +
            "  vec2 uv = vec2(0.5 + az / uArc + uParams.x, (uElev.y - elev) / (uElev.y - uElev.x));\n" +
            "  vec3 c = texture2D(uTex, uv * vec2(3.0, .8)).rgb;\n" +
            "  float l = dot(c.rg, vec2(.65, .35));\n" +
            "  float a = smoothstep(uParams.z, uParams.w, l) * uParams.y;\n" +
            "  float fade = smoothstep(0.0, 0.46, uv.y) * (1.0 - smoothstep(0.54, 1.0, uv.y));\n" +
            "  a *= fade;\n" +
            "  if (a < 0.004) a = 0.0;\n" +
            "  gl_FragColor = vec4(uTint, a);\n" +
            "}\n";

    static final String BG_MIST_FS =
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
            "precision highp float;\n" +
            "#else\n" +
            "precision mediump float;\n" +
            "#endif\n" +
            "varying vec2 vNdc;\n" +
            "uniform vec3 uRayC;\n" +
            "uniform vec3 uRayR;\n" +
            "uniform vec3 uRayU;\n" +
            "uniform vec3 uBgRight;\n" +
            "uniform vec3 uBgFwd;\n" +
            "uniform float uTime;\n" +
            "uniform sampler2D uNoiseTex;\n" +
            "uniform vec3 uMistCool;\n" +
            "uniform vec3 uMistWarm;\n" +
            "uniform float uSunAz;\n" +
            "uniform float uAlpha;\n" +
            "void main() {\n" +
            "  vec3 d = normalize(uRayC + uRayR * vNdc.x + uRayU * vNdc.y);\n" +
            "  vec3 dl = vec3(dot(d, uBgRight), d.y, dot(d, uBgFwd));\n" +
            "  float az = atan(dl.x, dl.z);\n" +
            "  float elev = asin(clamp(dl.y, -1.0, 1.0));\n" +
            // Soft valley haze band centred a little below the horizon.
            "  float band = exp(-400.0 * (elev + .030) * (elev + .030));\n" +
            "  float fill = exp(-75.6 * (elev + .015) * (elev + .015)) * 0.42;\n" +
            "  float mask = clamp(band + fill, 0.0, 1.0);\n" +
            "  vec2 n1uv = vec2(az * 0.90 + uTime * 0.012, (elev + 0.35) * 2.1);\n" +
            "  vec2 n2uv = vec2(az * 1.55 - uTime * 0.008 + 0.31, (elev + 0.35) * 3.4 + 0.43);\n" +
            "  float n1 = texture2D(uNoiseTex, n1uv).r;\n" +
            "  float n2 = texture2D(uNoiseTex, n2uv).g;\n" +
            "  float wisps = smoothstep(0.22, 0.78, n1 * 0.72 + n2 * 0.42);\n" +
            "  float a = mask * (0.30 + 0.70 * wisps) * uAlpha;\n" +
            "  float dAz = az - uSunAz;\n" +
            "  dAz = atan(sin(dAz), cos(dAz));\n" +
            "  float sunProx = exp(-(dAz * dAz) / (2.0 * 0.80 * 0.80));\n" +
            "  vec3 col = mix(uMistCool, uMistWarm, sunProx * 0.40);\n" +
            "  if (a < 0.004) a = 0.0;\n" +
            "  gl_FragColor = vec4(col, clamp(a, 0.0, 0.85));\n" +
            "}\n";

    static final String BG_GLOW_FS =
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
            "precision highp float;\n" +
            "#else\n" +
            "precision mediump float;\n" +
            "#endif\n" +
            "varying vec2 vNdc;\n" +
            "uniform vec3 uRayC;\n" +
            "uniform vec3 uRayR;\n" +
            "uniform vec3 uRayU;\n" +
            "uniform vec3 uBgRight;\n" +
            "uniform vec3 uBgFwd;\n" +
            "uniform vec3 uSunLocal;\n" +
            "void main() {\n" +
            "  vec3 d = normalize(uRayC + uRayR * vNdc.x + uRayU * vNdc.y);\n" +
            "  vec3 dl = vec3(dot(d, uBgRight), d.y, dot(d, uBgFwd));\n" +
            "  float ang = acos(clamp(dot(dl, uSunLocal), -1.0, 1.0));\n" +
            "  float g1 = exp(-(ang * ang) / (2.0 * 0.018 * 0.018));\n" +
            "  float g2 = exp(-(ang * ang) / (2.0 * 0.075 * 0.075));\n" +
            "  float g3 = exp(-(ang * ang) / (2.0 * 0.22 * 0.22));\n" +
            "  float g4 = exp(-(ang * ang) / (2.0 * 0.52 * 0.52));\n" +
            "  vec3 col = vec3(1.00, 0.86, 0.64) * g1 * 0.10\n" +
            "           + vec3(1.00, 0.55, 0.19) * g2 * 0.13\n" +
            "           + vec3(1.00, 0.56, 0.36) * g3 * 0.17\n" +
            "           + vec3(0.96, 0.50, 0.40) * g4 * 0.075;\n" +
            "  gl_FragColor = vec4(col, 1.0);\n" +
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

    static final String LIGHTS_VS = CURVE +
            "uniform mat4 uMVP;\n" +
            "uniform float uTime;\n" +
            "uniform float uPointScale;\n" +
            "attribute vec3 aPos;\n" +
            "attribute vec4 aColor;\n" +
            "varying vec4 vColor;\n" +
            "void main() {\n" +
            "  vec4 p = uMVP * vec4(aPos.x+bend(aPos.z),aPos.yz,1.0);\n" +
            "  gl_Position = p;\n" +
            "  float tw = 0.62 + 0.38 * sin(uTime * 2.4 + aColor.a * 6.2831);\n" +
            "  vColor = vec4(aColor.rgb * (0.65 + 0.85 * tw), 1.0 - smoothstep(48.0,125.0,p.w));\n" +
            "  float sizeW = 0.72 + 0.29 * tw;\n" +
            "  gl_PointSize = clamp(sizeW * uPointScale / max(p.w, 1.0), 2.0, 48.0);\n" +
            "}\n";

    static final String LIGHTS_FS =
            "precision mediump float;\n" +
            "uniform sampler2D uPointTex;\n" +
            "varying vec4 vColor;\n" +
            "void main() {\n" +
            "  float a = texture2D(uPointTex, gl_PointCoord).a;\n" +
            "  gl_FragColor = vec4(vColor.rgb, vColor.a * a * (.32 + .68 * smoothstep(.72,1.0,a)));\n" +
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
            "  gl_FragColor = vec4(1.0, 0.97, 0.94, sqrt(a) * vAlpha);\n" +
            "}\n";
}
