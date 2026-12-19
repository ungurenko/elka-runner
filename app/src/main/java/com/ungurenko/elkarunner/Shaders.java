package com.ungurenko.elkarunner;

final class Shaders {
    private Shaders() {}

    static final String WORLD_VS =
            "uniform mat4 uMVP;\n" +
            "uniform mat4 uModel;\n" +
            "uniform vec3 uCamPos;\n" +
            "uniform vec3 uLightDir;\n" +
            "uniform vec2 uFogRange;\n" +
            "attribute vec3 aPos;\n" +
            "attribute vec3 aNormal;\n" +
            "attribute vec4 aColor;\n" +
            "varying vec4 vColor;\n" +
            "varying float vFog;\n" +
            "void main() {\n" +
            "  vec4 wp = uModel * vec4(aPos, 1.0);\n" +
            "  vec3 n = normalize(mat3(uModel[0].xyz, uModel[1].xyz, uModel[2].xyz) * aNormal);\n" +
            "  float ndl = max(dot(n, uLightDir), 0.0);\n" +
            "  float light = 0.58 + 0.50 * ndl;\n" +
            "  vColor = vec4(aColor.rgb * light, aColor.a);\n" +
            "  gl_Position = uMVP * wp;\n" +
            "  float dist = distance(wp.xyz, uCamPos);\n" +
            "  vFog = clamp((dist - uFogRange.x) / (uFogRange.y - uFogRange.x), 0.0, 1.0);\n" +
            "}\n";

    static final String WORLD_FS =
            "precision mediump float;\n" +
            "varying vec4 vColor;\n" +
            "varying float vFog;\n" +
            "uniform vec3 uFogColor;\n" +
            "uniform vec4 uTint;\n" +
            "void main() {\n" +
            "  vec3 c = mix(vColor.rgb * uTint.rgb, uFogColor, vFog);\n" +
            "  gl_FragColor = vec4(c, vColor.a * uTint.a);\n" +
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
            "varying vec2 vUV;\n" +
            "void main() {\n" +
            "  vec4 c = texture2D(uTex, vUV);\n" +
            "  gl_FragColor = vec4(c.rgb * uTint.rgb, c.a * uTint.a);\n" +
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
}
