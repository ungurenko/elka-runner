package com.ungurenko.elkarunner;

import android.content.Context;
import android.opengl.GLES20;
import android.util.Log;

/**
 * Five-plane sunset backdrop:
 *   1. sky: procedural gradient, drifting clouds and the setting sun;
 *   2. far peaks: snow summits, light and soft, strongest atmospheric perspective;
 *   3. middle ridges: forest, rocks, crisp silhouettes;
 *   4. near foothills: pine forests;
 *   5. gameplay world is drawn on top by {@link GameRenderer}.
 * Each rendered plane sits at its own parallax distance and has its own detail,
 * contrast, saturation and haze. Everything is mapped onto a cylindrical arc
 * around the camera using the exact view ray, so roll and pitch stay natural.
 */
final class Backdrop {
    private static final String TAG = "Elka";

    static final float CLEAR_R = 0.46f, CLEAR_G = 0.42f, CLEAR_B = 0.74f;

    // Rendered planes cover +/-70 deg of azimuth: FOV (86 deg) + parallax + roll margin.
    private static final float ARC = (float) Math.toRadians(140.0);
    static final float SUN_AZ = (float) Math.toRadians(-22.0);
    static final float SUN_EL = (float) Math.toRadians(5.8);

    private static final float[] HAZE_COOL = {0.49f, 0.60f, 0.91f};
    private static final float[] HAZE_WARM = {1.00f, 0.58f, 0.44f};
    private static final float[] MIST_COOL = {0.60f, 0.62f, 0.97f};
    private static final float[] MIST_WARM = {1.00f, 0.80f, 0.72f};

    // Per rendered plane:
    // radius, elevMin deg, elevMax deg, saturation, contrast, brightness, mip bias,
    // haze base, haze low, haze sun warmth, alpha, low start, low end, bottom fade, edge fade
    private static final float[][] LAYERS = {
            {950f, -16f, 19f, 1f, 1f, 1f, 0f, .05f, .54f, .83f, 1f, .24f, .70f, .12f, .045f},
            {380f, -16f, 19f, 1f, 1f, 1f, 0f, .10f, .62f, .79f, 1f, .42f, .79f, .12f, .045f},
            {160f, -16f, 19f, 1f, 1f, 1f, 0f, .08f, .76f, .59f, 1f, .53f, .80f, .10f, .045f},
    };
    private static final String[] LAYER_ASSETS = {
            "textures/alps_0.png", "textures/alps_1.png", "textures/alps_2.png"
    };

    private final Context ctx;

    private int progSky, progLayer, progCloud, progMist, progGlow;

    private int aSkyPos, aSkyUV, uSkyRayC, uSkyRayR, uSkyRayU, uSkyBgRight, uSkyBgFwd;
    private int uSkySunLocal, uSkyTime, uSkyCloudTex;

    private int aLayerPos, aLayerUV, uLayerRayC, uLayerRayR, uLayerRayU, uLayerBgRight, uLayerBgFwd;
    private int uLayerParallax, uLayerRadius, uLayerArc, uLayerElev, uLayerTex;
    private int uLayerGrade, uLayerHaze, uLayerFade, uLayerHazeCool, uLayerHazeWarm, uLayerSunAz;

    private int aCloudPos, aCloudUV, uCloudRayC, uCloudRayR, uCloudRayU, uCloudBgRight, uCloudBgFwd;
    private int uCloudParallax, uCloudRadius, uCloudArc, uCloudElev, uCloudTex, uCloudParams, uCloudTint;

    private int aMistPos, aMistUV, uMistRayC, uMistRayR, uMistRayU, uMistBgRight, uMistBgFwd;
    private int uMistTime, uMistNoiseTex, uMistCool, uMistWarm, uMistSunAz, uMistAlpha;

    private int aGlowPos, aGlowUV, uGlowRayC, uGlowRayR, uGlowRayU, uGlowBgRight, uGlowBgFwd;
    private int uGlowSunLocal;

    private TexMesh quad;
    private final int[] layerTex = new int[3];
    private int texSkyClouds, texNoise;

    Backdrop(Context ctx) {
        this.ctx = ctx;
    }

    // ---------------------------------------------------------------- init

    void onSurfaceCreated() {
        progSky = link(Shaders.BG_VS, Shaders.BG_SKY_FS);
        aSkyPos = a(progSky, "aPos");
        aSkyUV = a(progSky, "aUV");
        uSkyRayC = u(progSky, "uRayC");
        uSkyRayR = u(progSky, "uRayR");
        uSkyRayU = u(progSky, "uRayU");
        uSkyBgRight = u(progSky, "uBgRight");
        uSkyBgFwd = u(progSky, "uBgFwd");
        uSkySunLocal = u(progSky, "uSunLocal");
        uSkyTime = u(progSky, "uTime");
        uSkyCloudTex = u(progSky, "uCloudTex");

        progLayer = link(Shaders.BG_VS, Shaders.BG_LAYER_FS);
        aLayerPos = a(progLayer, "aPos");
        aLayerUV = a(progLayer, "aUV");
        uLayerRayC = u(progLayer, "uRayC");
        uLayerRayR = u(progLayer, "uRayR");
        uLayerRayU = u(progLayer, "uRayU");
        uLayerBgRight = u(progLayer, "uBgRight");
        uLayerBgFwd = u(progLayer, "uBgFwd");
        uLayerParallax = u(progLayer, "uParallax");
        uLayerRadius = u(progLayer, "uRadius");
        uLayerArc = u(progLayer, "uArc");
        uLayerElev = u(progLayer, "uElev");
        uLayerTex = u(progLayer, "uTex");
        uLayerGrade = u(progLayer, "uGrade");
        uLayerHaze = u(progLayer, "uHaze");
        uLayerFade = u(progLayer, "uFade");
        uLayerHazeCool = u(progLayer, "uHazeCool");
        uLayerHazeWarm = u(progLayer, "uHazeWarm");
        uLayerSunAz = u(progLayer, "uSunAz");

        progCloud = link(Shaders.BG_VS, Shaders.BG_CLOUD_FS);
        aCloudPos = a(progCloud, "aPos");
        aCloudUV = a(progCloud, "aUV");
        uCloudRayC = u(progCloud, "uRayC");
        uCloudRayR = u(progCloud, "uRayR");
        uCloudRayU = u(progCloud, "uRayU");
        uCloudBgRight = u(progCloud, "uBgRight");
        uCloudBgFwd = u(progCloud, "uBgFwd");
        uCloudParallax = u(progCloud, "uParallax");
        uCloudRadius = u(progCloud, "uRadius");
        uCloudArc = u(progCloud, "uArc");
        uCloudElev = u(progCloud, "uElev");
        uCloudTex = u(progCloud, "uTex");
        uCloudParams = u(progCloud, "uParams");
        uCloudTint = u(progCloud, "uTint");

        progMist = link(Shaders.BG_VS, Shaders.BG_MIST_FS);
        aMistPos = a(progMist, "aPos");
        aMistUV = a(progMist, "aUV");
        uMistRayC = u(progMist, "uRayC");
        uMistRayR = u(progMist, "uRayR");
        uMistRayU = u(progMist, "uRayU");
        uMistBgRight = u(progMist, "uBgRight");
        uMistBgFwd = u(progMist, "uBgFwd");
        uMistTime = u(progMist, "uTime");
        uMistNoiseTex = u(progMist, "uNoiseTex");
        uMistCool = u(progMist, "uMistCool");
        uMistWarm = u(progMist, "uMistWarm");
        uMistSunAz = u(progMist, "uSunAz");
        uMistAlpha = u(progMist, "uAlpha");

        progGlow = link(Shaders.BG_VS, Shaders.BG_GLOW_FS);
        aGlowPos = a(progGlow, "aPos");
        aGlowUV = a(progGlow, "aUV");
        uGlowRayC = u(progGlow, "uRayC");
        uGlowRayR = u(progGlow, "uRayR");
        uGlowRayU = u(progGlow, "uRayU");
        uGlowBgRight = u(progGlow, "uBgRight");
        uGlowBgFwd = u(progGlow, "uBgFwd");
        uGlowSunLocal = u(progGlow, "uSunLocal");

        quad = new TexMesh(
                new float[]{-1f, -1f, 0f, 1f, -1f, 0f, 1f, 1f, 0f, -1f, 1f, 0f}, 12,
                new float[]{0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f}, 8,
                new short[]{0, 1, 2, 0, 2, 3}, 6);

        for (int i = 0; i < layerTex.length; i++) {
            layerTex[i] = Texture.load(ctx, LAYER_ASSETS[i], false);
        }
        texSkyClouds = Texture.load(ctx, "textures/sky_clouds.png", true);
        texNoise = Texture.makeMistNoiseTexture();
        Log.i(TAG, "Backdrop ready: 3 rendered planes, clouds, mist");
    }

    private static int compile(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) Log.e(TAG, "backdrop shader error: " + GLES20.glGetShaderInfoLog(s));
        return s;
    }

    private static int link(String vs, String fs) {
        int v = compile(GLES20.GL_VERTEX_SHADER, vs);
        int f = compile(GLES20.GL_FRAGMENT_SHADER, fs);
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, v);
        GLES20.glAttachShader(p, f);
        GLES20.glLinkProgram(p);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) Log.e(TAG, "backdrop link error: " + GLES20.glGetProgramInfoLog(p));
        GLES20.glDeleteShader(v);
        GLES20.glDeleteShader(f);
        return p;
    }

    private static int u(int p, String n) { return GLES20.glGetUniformLocation(p, n); }
    private static int a(int p, String n) { return GLES20.glGetAttribLocation(p, n); }

    // ---------------------------------------------------------------- draw

    /**
     * Draws the whole backdrop behind the gameplay world.
     *
     * @param yaw          azimuth the backdrop is centred on (world forward = 0, menu tracks the orbit)
     * @param parallaxLat  lateral camera travel in metres, drives ridge-to-ridge parallax
     * @param parallaxVert vertical camera travel in metres (jumps), stronger on near planes
     */
    void draw(float time, float[] view, float aspect, float tanHalfY,
              float yaw, float parallaxLat, float parallaxVert) {
        float rx = view[0], ry = view[4], rz = view[8];
        float ux = view[1], uy = view[5], uz = view[9];
        float fx = -view[2], fy = -view[6], fz = -view[10];
        float tanHalfX = tanHalfY * aspect;
        rayCx = fx; rayCy = fy; rayCz = fz;
        rayRx = rx * tanHalfX; rayRy = ry * tanHalfX; rayRz = rz * tanHalfX;
        rayUx = ux * tanHalfY; rayUy = uy * tanHalfY; rayUz = uz * tanHalfY;
        bgFwdX = (float) Math.sin(yaw);
        bgFwdZ = -(float) Math.cos(yaw);
        bgRightX = (float) Math.cos(yaw);
        bgRightZ = (float) Math.sin(yaw);
        float sunX = (float) (Math.sin(SUN_AZ) * Math.cos(SUN_EL));
        float sunY = (float) Math.sin(SUN_EL);
        float sunZ = (float) (Math.cos(SUN_AZ) * Math.cos(SUN_EL));

        // Opaque geometry has already written depth. Only uncovered pixels
        // still equal the clear value at the far plane (GL_LEQUAL).
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDepthMask(false);
        GLES20.glDisable(GLES20.GL_BLEND);

        // ---- 1. Sky: gradient, slow clouds, setting sun ----
        GLES20.glUseProgram(progSky);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texSkyClouds);
        GLES20.glUniform1i(uSkyCloudTex, 0);
        applyBasis(uSkyRayC, uSkyRayR, uSkyRayU, uSkyBgRight, uSkyBgFwd);
        GLES20.glUniform3f(uSkySunLocal, sunX, sunY, sunZ);
        GLES20.glUniform1f(uSkyTime, time);
        quad.bind(aSkyPos, aSkyUV);
        quad.draw();

        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);

        // ---- 2. Far snowy peaks ----
        drawLayer(0, parallaxLat, parallaxVert);

        // ---- 3. Clouds drifting between the far peaks and the middle ridge ----
        drawCloud(parallaxLat, parallaxVert, 560f, -3f, 5f, 0.0030f, 0f,
                0.37f, 0.39f, 0.72f, 1.00f, 0.79f, 0.69f);
        drawCloud(parallaxLat, parallaxVert, 460f, -5f, 2f, -0.0018f, 0.37f,
                0.25f, 0.43f, 0.76f, 0.97f, 0.84f, 0.94f);

        // ---- 4. Middle ridges, forests and rocks ----
        drawLayer(1, parallaxLat, parallaxVert);

        // ---- 5. Bluish-violet valley haze ----
        GLES20.glUseProgram(progMist);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texNoise);
        GLES20.glUniform1i(uMistNoiseTex, 0);
        applyBasis(uMistRayC, uMistRayR, uMistRayU, uMistBgRight, uMistBgFwd);
        GLES20.glUniform1f(uMistTime, time);
        GLES20.glUniform3f(uMistCool, MIST_COOL[0], MIST_COOL[1], MIST_COOL[2]);
        GLES20.glUniform3f(uMistWarm, MIST_WARM[0], MIST_WARM[1], MIST_WARM[2]);
        GLES20.glUniform1f(uMistSunAz, SUN_AZ);
        GLES20.glUniform1f(uMistAlpha, 0.48f);
        quad.bind(aMistPos, aMistUV);
        quad.draw();

        // ---- 6. Near foothills: pine forests ----
        drawLayer(2, parallaxLat, parallaxVert);

        // ---- 7. Soft bloom of the setting sun over the silhouettes ----
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE);
        GLES20.glUseProgram(progGlow);
        applyBasis(uGlowRayC, uGlowRayR, uGlowRayU, uGlowBgRight, uGlowBgFwd);
        GLES20.glUniform3f(uGlowSunLocal, sunX, sunY, sunZ);
        quad.bind(aGlowPos, aGlowUV);
        quad.draw();

        GLES20.glDisable(GLES20.GL_BLEND);
    }

    private void applyBasis(int uC, int uR, int uU, int uRight, int uFwd) {
        GLES20.glUniform3f(uC, rayCx, rayCy, rayCz);
        GLES20.glUniform3f(uR, rayRx, rayRy, rayRz);
        GLES20.glUniform3f(uU, rayUx, rayUy, rayUz);
        GLES20.glUniform3f(uRight, bgRightX, 0f, bgRightZ);
        GLES20.glUniform3f(uFwd, bgFwdX, 0f, bgFwdZ);
    }

    private void drawLayer(int idx, float parallaxLat, float parallaxVert) {
        float[] L = LAYERS[idx];
        GLES20.glUseProgram(progLayer);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, layerTex[idx]);
        GLES20.glUniform1i(uLayerTex, 0);
        applyBasis(uLayerRayC, uLayerRayR, uLayerRayU, uLayerBgRight, uLayerBgFwd);
        GLES20.glUniform2f(uLayerParallax, parallaxLat, parallaxVert);
        GLES20.glUniform1f(uLayerRadius, L[0]);
        GLES20.glUniform1f(uLayerArc, ARC);
        GLES20.glUniform2f(uLayerElev, (float) Math.toRadians(L[1]), (float) Math.toRadians(L[2]));
        GLES20.glUniform4f(uLayerGrade, L[3], L[4], L[5], L[6]);
        GLES20.glUniform4f(uLayerHaze, L[7], L[8], L[9], L[10]);
        GLES20.glUniform4f(uLayerFade, L[11], L[12], L[13], L[14]);
        GLES20.glUniform3f(uLayerHazeCool, HAZE_COOL[0], HAZE_COOL[1], HAZE_COOL[2]);
        GLES20.glUniform3f(uLayerHazeWarm, HAZE_WARM[0], HAZE_WARM[1], HAZE_WARM[2]);
        GLES20.glUniform1f(uLayerSunAz, SUN_AZ);
        quad.bind(aLayerPos, aLayerUV);
        quad.draw();
    }

    private void drawCloud(float parallaxLat, float parallaxVert,
                           float radius, float elevMinDeg, float elevMaxDeg,
                           float drift, float offset, float opacity,
                           float lumaLo, float lumaHi, float tr, float tg, float tb) {
        GLES20.glUseProgram(progCloud);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texNoise);
        GLES20.glUniform1i(uCloudTex, 0);
        applyBasis(uCloudRayC, uCloudRayR, uCloudRayU, uCloudBgRight, uCloudBgFwd);
        GLES20.glUniform2f(uCloudParallax, parallaxLat, parallaxVert);
        GLES20.glUniform1f(uCloudRadius, radius);
        GLES20.glUniform1f(uCloudArc, ARC);
        GLES20.glUniform2f(uCloudElev,
                (float) Math.toRadians(elevMinDeg), (float) Math.toRadians(elevMaxDeg));
        GLES20.glUniform4f(uCloudParams, drift, opacity, lumaLo, lumaHi);
        GLES20.glUniform3f(uCloudTint, tr, tg, tb);
        quad.bind(aCloudPos, aCloudUV);
        quad.draw();
    }

    // Cached camera basis for the current frame.
    private float rayCx, rayCy, rayCz, rayRx, rayRy, rayRz, rayUx, rayUy, rayUz;
    private float bgRightX, bgRightZ, bgFwdX, bgFwdZ;
}
