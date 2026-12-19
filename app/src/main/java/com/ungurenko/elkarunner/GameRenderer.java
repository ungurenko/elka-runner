package com.ungurenko.elkarunner;

import android.content.Context;
import android.opengl.GLES20;
import android.opengl.Matrix;
import android.util.Log;

import java.util.Random;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** OpenGL ES 2.0 renderer: slope terrain, big tree, ramps, obstacles, hero, shadow, glows, snow and lights. */
final class GameRenderer {
    private static final String TAG = "Elka";
    private static final int MODE_MENU = 0;
    private static final int MODE_PLAYING = 1;

    private final Context ctx;
    private final GameState state;

    private int width, height;
    private float pointScale = 650f;

    // Programs and locations.
    private int progWorld, progFlat, progTex, progSnow, progLights;
    private int aWorldPos, aWorldNorm, aWorldCol, uWorldMVP, uWorldModel, uWorldCam, uWorldLight, uWorldFogRange, uWorldFogColor, uWorldTint;
    private int aFlatPos, aFlatCol, uFlatMVP, uFlatColor;
    private int aTexPos, aTexUV, uTexMVP, uTexSampler, uTexTint;
    private int aSnowPos, uSnowVP, uSnowCam, uSnowTime, uSnowPointScale, uSnowBox, uSnowTex;
    private int aLightsPos, aLightsCol, uLightsMVP, uLightsTime, uLightsPointScale, uLightsTex;

    // Meshes and textures.
    private Mesh slopeMesh, treeMesh, rampMesh, runnerMesh, snowmanMesh, giftRedMesh, giftTealMesh, iceMesh, starMesh;
    private TexMesh panoramaMesh, spriteMesh, shadowMesh;
    private PointCloud snowCloud, lightsCloud, sideLightsCloud;
    private int texMountains, texPoint, texGlow;

    // Matrices (preallocated).
    private final float[] proj = new float[16];
    private final float[] view = new float[16];
    private final float[] vp = new float[16];
    private final float[] mvp = new float[16];
    private final float[] model = new float[16];

    // Camera.
    private float camX, camY, camZ, lookX, lookY, lookZ;
    private float camSmoothX = 0f;
    private float menuAngle = 2.35f;

    // Look.
    private float skyR = 0.20f, skyG = 0.25f, skyB = 0.55f;
    private final float[] lightDir = {-0.49f, 0.77f, 0.38f};
    private final float[] fogColor = {0.78f, 0.63f, 0.82f};

    GameRenderer(Context ctx, GameState state) {
        this.ctx = ctx;
        this.state = state;
    }

    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        initPrograms();

        slopeMesh = new Mesh(WorldBuilder.buildSlope());
        treeMesh = new Mesh(WorldBuilder.buildTree());
        rampMesh = new Mesh(CharacterBuilder.buildRamp());
        runnerMesh = new Mesh(CharacterBuilder.buildRunner());
        snowmanMesh = new Mesh(CharacterBuilder.buildSnowman());
        giftRedMesh = new Mesh(CharacterBuilder.buildGift(new float[]{0.89f, 0.22f, 0.31f}, new float[]{1f, 0.82f, 0.30f}));
        giftTealMesh = new Mesh(CharacterBuilder.buildGift(new float[]{0.10f, 0.60f, 0.66f}, new float[]{0.97f, 0.97f, 1.0f}));
        iceMesh = new Mesh(CharacterBuilder.buildIce());
        starMesh = new Mesh(CharacterBuilder.buildStar());
        shadowMesh = makeShadowMesh();
        panoramaMesh = WorldBuilder.buildPanorama();
        spriteMesh = makeSpriteMesh();

        float[][] lights = WorldBuilder.buildLights();
        lightsCloud = new PointCloud(lights[0], lights[1], lights[0].length / 3);
        float[][] sideLights = WorldBuilder.buildSideLights();
        sideLightsCloud = new PointCloud(sideLights[0], sideLights[1], sideLights[0].length / 3);
        snowCloud = new PointCloud(makeSnowSeeds(560), null, 560);

        texMountains = Texture.load(ctx, "textures/mountains.png", true, true);
        texPoint = Texture.makePointTexture();
        texGlow = Texture.makeGlowTexture();
        skyR = Texture.skyColor[0];
        skyG = Texture.skyColor[1];
        skyB = Texture.skyColor[2];

        GLES20.glDisable(GLES20.GL_CULL_FACE);
        GLES20.glDepthFunc(GLES20.GL_LEQUAL);
        Log.i(TAG, "GL ready: " + GLES20.glGetString(GLES20.GL_RENDERER));
    }

    public void onSurfaceChanged(GL10 gl, int w, int h) {
        width = w;
        height = h;
        GLES20.glViewport(0, 0, w, h);
        float aspect = w / (float) Math.max(1, h);
        Matrix.perspectiveM(proj, 0, 58f, aspect, 0.4f, 480f);
        pointScale = h * 0.5f / (float) Math.tan(Math.toRadians(29.0));
    }

    private float[] makeSnowSeeds(int n) {
        Random r = new Random(3);
        float[] p = new float[n * 3];
        for (int i = 0; i < p.length; i++) p[i] = r.nextFloat();
        return p;
    }

    private TexMesh makeShadowMesh() {
        float[] pos = {-0.5f, 0f, -0.5f, 0.5f, 0f, -0.5f, 0.5f, 0f, 0.5f, -0.5f, 0f, 0.5f};
        float[] uv = {0, 0, 1, 0, 1, 1, 0, 1};
        short[] idx = {0, 1, 2, 0, 2, 3};
        return new TexMesh(pos, pos.length, uv, uv.length, idx, idx.length);
    }

    private TexMesh makeSpriteMesh() {
        float[] pos = {-0.5f, -0.5f, 0, 0.5f, -0.5f, 0, 0.5f, 0.5f, 0, -0.5f, 0.5f, 0};
        float[] uv = {0, 0, 1, 0, 1, 1, 0, 1};
        short[] idx = {0, 1, 2, 0, 2, 3};
        return new TexMesh(pos, pos.length, uv, uv.length, idx, idx.length);
    }

    // ---------------------------------------------------------------- programs

    private static int compile(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) {
            Log.e(TAG, "shader error: " + GLES20.glGetShaderInfoLog(s));
        }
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
        if (ok[0] == 0) Log.e(TAG, "link error: " + GLES20.glGetProgramInfoLog(p));
        GLES20.glDeleteShader(v);
        GLES20.glDeleteShader(f);
        return p;
    }

    private static int u(int p, String n) { return GLES20.glGetUniformLocation(p, n); }
    private static int a(int p, String n) { return GLES20.glGetAttribLocation(p, n); }

    private void initPrograms() {
        progWorld = link(Shaders.WORLD_VS, Shaders.WORLD_FS);
        aWorldPos = a(progWorld, "aPos");
        aWorldNorm = a(progWorld, "aNormal");
        aWorldCol = a(progWorld, "aColor");
        uWorldMVP = u(progWorld, "uMVP");
        uWorldModel = u(progWorld, "uModel");
        uWorldCam = u(progWorld, "uCamPos");
        uWorldLight = u(progWorld, "uLightDir");
        uWorldFogRange = u(progWorld, "uFogRange");
        uWorldFogColor = u(progWorld, "uFogColor");
        uWorldTint = u(progWorld, "uTint");

        progFlat = link(Shaders.FLAT_VS, Shaders.FLAT_FS);
        aFlatPos = a(progFlat, "aPos");
        aFlatCol = a(progFlat, "aColor");
        uFlatMVP = u(progFlat, "uMVP");
        uFlatColor = u(progFlat, "uColor");

        progTex = link(Shaders.TEX_VS, Shaders.TEX_FS);
        aTexPos = a(progTex, "aPos");
        aTexUV = a(progTex, "aUV");
        uTexMVP = u(progTex, "uMVP");
        uTexSampler = u(progTex, "uTex");
        uTexTint = u(progTex, "uTint");

        progSnow = link(Shaders.SNOW_VS, Shaders.SNOW_FS);
        aSnowPos = a(progSnow, "aPos");
        uSnowVP = u(progSnow, "uVP");
        uSnowCam = u(progSnow, "uCamPos");
        uSnowTime = u(progSnow, "uTime");
        uSnowPointScale = u(progSnow, "uPointScale");
        uSnowBox = u(progSnow, "uBox");
        uSnowTex = u(progSnow, "uPointTex");

        progLights = link(Shaders.LIGHTS_VS, Shaders.LIGHTS_FS);
        aLightsPos = a(progLights, "aPos");
        aLightsCol = a(progLights, "aColor");
        uLightsMVP = u(progLights, "uMVP");
        uLightsTime = u(progLights, "uTime");
        uLightsPointScale = u(progLights, "uPointScale");
        uLightsTex = u(progLights, "uPointTex");
    }

    // ---------------------------------------------------------------- camera

    private void updateCamera(float dt, int mode) {
        if (mode == MODE_MENU) {
            menuAngle += dt * 0.075f;
            float gy = WorldBuilder.terrainH(WorldBuilder.TREE_X, WorldBuilder.TREE_S);
            float r = 29.5f;
            camX = WorldBuilder.TREE_X + r * sinf(menuAngle);
            camZ = -WorldBuilder.TREE_S + r * cosf(menuAngle);
            camY = gy + 7.4f;
            lookX = WorldBuilder.TREE_X;
            lookY = gy + 6.3f;
            lookZ = -WorldBuilder.TREE_S;
            camSmoothX = 0f;
        } else {
            camSmoothX += (state.x * 0.85f - camSmoothX) * Math.min(1f, dt * 4f);
            float camS = state.distance - 9.5f;
            camX = camSmoothX;
            camY = WorldBuilder.terrainH(camX, camS) + 5.0f + state.y * 0.35f;
            camZ = -camS;
            float lookS = state.distance + 11f;
            lookX = camSmoothX * 0.7f + state.x * 0.3f;
            lookY = WorldBuilder.terrainH(state.x, state.distance) + 1.5f + state.y * 0.35f;
            lookZ = -lookS;
        }
    }

    private static float sinf(float a) { return (float) Math.sin(a); }
    private static float cosf(float a) { return (float) Math.cos(a); }
    private static float clamp(float v, float lo, float hi) { return v < lo ? lo : (v > hi ? hi : v); }

    // ---------------------------------------------------------------- draw

    void draw(float time, float dt, int mode) {
        updateCamera(dt, mode);
        Matrix.setLookAtM(view, 0, camX, camY, camZ, lookX, lookY, lookZ, 0f, 1f, 0f);
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0);

        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glClearColor(skyR, skyG, skyB, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);

        float treeBaseY = WorldBuilder.terrainH(WorldBuilder.TREE_X, WorldBuilder.TREE_S);
        float tiltDeg = (float) Math.toDegrees(Math.atan(WorldBuilder.SLOPE));

        // ---- 1. Sky panorama dome ----
        GLES20.glUseProgram(progTex);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texMountains);
        GLES20.glUniform1i(uTexSampler, 0);
        GLES20.glUniform4f(uTexTint, 1f, 1f, 1f, 1f);
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, camX, camY, camZ);
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        GLES20.glUniformMatrix4fv(uTexMVP, 1, false, mvp, 0);
        panoramaMesh.bind(aTexPos, aTexUV);
        panoramaMesh.draw();

        // ---- 2. Lit world: slope sections, tree, ramps, obstacles, stars, runner ----
        GLES20.glUseProgram(progWorld);
        GLES20.glUniform3f(uWorldCam, camX, camY, camZ);
        GLES20.glUniform3f(uWorldLight, lightDir[0], lightDir[1], lightDir[2]);
        GLES20.glUniform2f(uWorldFogRange, 70f, 190f);
        GLES20.glUniform3f(uWorldFogColor, fogColor[0], fogColor[1], fogColor[2]);

        int kBase = (int) Math.floor(state.distance / WorldBuilder.SECTION_LEN);
        for (int i = 0; i < WorldBuilder.SECTIONS; i++) {
            int k = kBase - 1 + i;
            float shift = WorldBuilder.SECTION_LEN * k;
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, 0f, -WorldBuilder.SLOPE * shift, -shift);
            drawLit(slopeMesh, model, 1f, 1f, 1f, 1f);
        }

        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, WorldBuilder.TREE_X, treeBaseY, -WorldBuilder.TREE_S);
        drawLit(treeMesh, model, 1f, 1f, 1f, 1f);

        int rampCount = state.ramps.size();
        for (int i = 0; i < rampCount; i++) {
            GameState.Ramp rp = state.ramps.get(i);
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, rp.x, WorldBuilder.terrainH(rp.x, rp.s), -rp.s);
            Matrix.rotateM(model, 0, 180f, 0f, 1f, 0f);
            Matrix.rotateM(model, 0, tiltDeg, 1f, 0f, 0f);
            float k = rp.used ? 0.78f : 1f;
            drawLit(rampMesh, model, k, k, k, 1f);
        }

        int obCount = state.obstacles.size();
        for (int i = 0; i < obCount; i++) {
            GameState.Obstacle ob = state.obstacles.get(i);
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, ob.x, WorldBuilder.terrainH(ob.x, ob.s), -ob.s);
            Matrix.rotateM(model, 0, ob.yaw, 0f, 1f, 0f);
            Matrix.scaleM(model, 0, ob.scale, ob.scale, ob.scale);
            Mesh mesh;
            switch (ob.type) {
                case GameState.OB_SNOWMAN: mesh = snowmanMesh; break;
                case GameState.OB_GIFT_RED: mesh = giftRedMesh; break;
                case GameState.OB_GIFT_TEAL: mesh = giftTealMesh; break;
                default: mesh = iceMesh; break;
            }
            drawLit(mesh, model, 1f, 1f, 1f, 1f);
        }

        int starCount = state.starsList.size();
        for (int i = 0; i < starCount; i++) {
            GameState.StarItem s = state.starsList.get(i);
            float gy = WorldBuilder.terrainH(s.x, s.s);
            float bob = 0.10f * sinf(time * 3.2f + s.phase);
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, s.x, gy + s.y + bob, -s.s);
            Matrix.rotateM(model, 0, (time * 140f + s.phase * 60f) % 360f, 0f, 1f, 0f);
            Matrix.scaleM(model, 0, 0.82f, 0.82f, 0.82f);
            drawLit(starMesh, model, 1f, 1f, 1f, 1f);
        }

        float px = state.x;
        float ps = state.distance;
        float baseY = WorldBuilder.terrainH(px, ps);
        float py = baseY + state.y;
        boolean rBlink = mode == MODE_PLAYING && state.invuln > 0f && !state.gameOver
                && (((int) (state.runTime * 11f)) & 1) == 0;
        if (!rBlink) {
            float leanRad, pitchRad;
            if (mode == MODE_MENU) {
                leanRad = 0.05f * sinf(time * 1.3f);
                pitchRad = 0f;
            } else {
                leanRad = clamp(state.vx * 0.055f, -0.5f, 0.5f);
                if (state.grounded) {
                    float rampPitch = (float) (Math.atan2(CharacterBuilder.RAMP_H, CharacterBuilder.RAMP_LEN)
                            - Math.atan(WorldBuilder.SLOPE));
                    pitchRad = state.y > 0.02f ? -rampPitch : 0f;
                } else {
                    pitchRad = clamp(-state.vy * 0.03f, -0.4f, 0.4f);
                    if (state.trickActive) pitchRad += state.trickAngle;
                }
            }
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, px, py, -ps);
            Matrix.rotateM(model, 0, 180f, 0f, 1f, 0f);
            Matrix.rotateM(model, 0, (float) Math.toDegrees(leanRad), 0f, 0f, 1f);
            Matrix.rotateM(model, 0, (float) Math.toDegrees(pitchRad), 1f, 0f, 0f);
            drawLit(runnerMesh, model, 1f, 1f, 1f, 1f);
        }

        // ---- 3. Soft blob shadow (textured, normal alpha blend) ----
        GLES20.glUseProgram(progTex);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glDepthMask(false);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texGlow);
        GLES20.glUniform1i(uTexSampler, 0);
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, px, baseY + 0.07f, -ps);
        Matrix.rotateM(model, 0, -tiltDeg, 1f, 0f, 0f);
        Matrix.scaleM(model, 0, 2.4f, 1f, 4.0f);
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        GLES20.glUniformMatrix4fv(uTexMVP, 1, false, mvp, 0);
        float shAlpha = 0.62f * (1f - Math.min(1f, state.y / 3.0f));
        GLES20.glUniform4f(uTexTint, 0.06f, 0.08f, 0.24f, shAlpha);
        shadowMesh.bind(aTexPos, aTexUV);
        shadowMesh.draw();

        // ---- 4. Additive glow sprites ----
        GLES20.glUseProgram(progTex);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texGlow);
        GLES20.glUniform1i(uTexSampler, 0);
        float glowSize = 6.2f + 0.5f * sinf(time * 2.4f);
        setBillboard(WorldBuilder.TREE_X, treeBaseY + WorldBuilder.STAR_Y, -WorldBuilder.TREE_S, glowSize);
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        GLES20.glUniformMatrix4fv(uTexMVP, 1, false, mvp, 0);
        GLES20.glUniform4f(uTexTint, 1.0f, 0.80f, 0.34f, 0.80f);
        spriteMesh.bind(aTexPos, aTexUV);
        spriteMesh.draw();
        GLES20.glUniform4f(uTexTint, 1.0f, 0.78f, 0.30f, 0.55f);
        for (int i = 0; i < starCount; i++) {
            GameState.StarItem s = state.starsList.get(i);
            float gy = WorldBuilder.terrainH(s.x, s.s);
            float bob = 0.10f * sinf(time * 3.2f + s.phase);
            setBillboard(s.x, gy + s.y + bob, -s.s, 2.0f);
            Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
            GLES20.glUniformMatrix4fv(uTexMVP, 1, false, mvp, 0);
            spriteMesh.bind(aTexPos, aTexUV);
            spriteMesh.draw();
        }

        // ---- 5. Snowfall ----
        GLES20.glUseProgram(progSnow);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texPoint);
        GLES20.glUniform1i(uSnowTex, 0);
        GLES20.glUniformMatrix4fv(uSnowVP, 1, false, vp, 0);
        GLES20.glUniform3f(uSnowCam, camX, camY, camZ);
        GLES20.glUniform1f(uSnowTime, time);
        GLES20.glUniform1f(uSnowPointScale, pointScale);
        GLES20.glUniform1f(uSnowBox, 50f);
        snowCloud.bindPos(aSnowPos);
        snowCloud.draw();

        // ---- 6. Garland lights ----
        GLES20.glUseProgram(progLights);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texPoint);
        GLES20.glUniform1i(uLightsTex, 0);
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, WorldBuilder.TREE_X, treeBaseY, -WorldBuilder.TREE_S);
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        GLES20.glUniformMatrix4fv(uLightsMVP, 1, false, mvp, 0);
        GLES20.glUniform1f(uLightsTime, time);
        GLES20.glUniform1f(uLightsPointScale, pointScale);
        lightsCloud.bindPosColor(aLightsPos, aLightsCol);
        lightsCloud.draw();
        for (int i = 0; i < WorldBuilder.SECTIONS; i++) {
            int k = kBase - 1 + i;
            float shift = WorldBuilder.SECTION_LEN * k;
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, 0f, -WorldBuilder.SLOPE * shift, -shift);
            Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
            GLES20.glUniformMatrix4fv(uLightsMVP, 1, false, mvp, 0);
            sideLightsCloud.bindPosColor(aLightsPos, aLightsCol);
            sideLightsCloud.draw();
        }

        // Clean up state for the next frame.
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
        for (int i = 0; i < 4; i++) GLES20.glDisableVertexAttribArray(i);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0);
    }

    /** World shader applies uModel to the vertex itself, so uMVP here is the view-projection matrix. */
    private void drawLit(Mesh mesh, float[] modelMat, float tr, float tg, float tb, float ta) {
        GLES20.glUniformMatrix4fv(uWorldMVP, 1, false, vp, 0);
        GLES20.glUniformMatrix4fv(uWorldModel, 1, false, modelMat, 0);
        GLES20.glUniform4f(uWorldTint, tr, tg, tb, ta);
        mesh.bind(aWorldPos, aWorldNorm, aWorldCol);
        mesh.draw();
    }

    /** Builds a camera-facing billboard matrix in {@link #model}. */
    private void setBillboard(float x, float y, float z, float size) {
        model[0] = view[0] * size; model[1] = view[4] * size; model[2] = view[8] * size; model[3] = 0f;
        model[4] = view[1] * size; model[5] = view[5] * size; model[6] = view[9] * size; model[7] = 0f;
        model[8] = view[2] * size; model[9] = view[6] * size; model[10] = view[10] * size; model[11] = 0f;
        model[12] = x; model[13] = y; model[14] = z; model[15] = 1f;
    }
}
