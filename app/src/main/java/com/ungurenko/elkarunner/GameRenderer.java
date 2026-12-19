package com.ungurenko.elkarunner;

import android.content.Context;
import android.opengl.GLES20;
import android.opengl.Matrix;
import android.util.Log;

import java.util.Random;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** OpenGL ES 2.0 renderer. Draws sky dome, world, obstacles, hero, shadow, glows, snow and garland lights. */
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
    private Mesh groundMesh, treeMesh, forestMesh, runnerMesh, snowmanMesh, giftRedMesh, giftTealMesh, iceMesh, starMesh;
    private TexMesh panoramaMesh, spriteMesh, shadowMesh;
    private PointCloud snowCloud, lightsCloud;
    private int texMountains, texPoint, texGlow;

    // Matrices (preallocated).
    private final float[] proj = new float[16];
    private final float[] view = new float[16];
    private final float[] vp = new float[16];
    private final float[] mvp = new float[16];
    private final float[] model = new float[16];

    // Camera.
    private float camX, camY, camZ, lookX, lookY, lookZ;
    private float camSmoothR = WorldBuilder.TRACK_MID + 4.9f;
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

        groundMesh = new Mesh(WorldBuilder.buildGround());
        treeMesh = new Mesh(WorldBuilder.buildTree());
        forestMesh = new Mesh(WorldBuilder.buildForest());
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
            float r = 29.5f;
            camX = r * sinf(menuAngle);
            camY = 7.4f;
            camZ = r * cosf(menuAngle);
            float sa = sinf(menuAngle), ca = cosf(menuAngle);
            float rad = r - 20f * (float) Math.cos(0.30);
            float tan = -20f * (float) Math.sin(0.30);
            lookX = rad * sa + tan * ca;
            lookY = 6.3f;
            lookZ = rad * ca - tan * sa;
            camSmoothR = state.laneR + 4.9f;
        } else {
            float th = state.theta;
            float target = state.laneR + 4.9f;
            camSmoothR += (target - camSmoothR) * Math.min(1f, dt * 3.0f);
            float s = sinf(th), c = cosf(th);
            float back = 8.6f;
            camX = camSmoothR * s - back * c;
            camY = 4.05f + state.y * 0.30f;
            camZ = camSmoothR * c + back * s;
            float lookR = Math.max(9.5f, state.laneR - 5.4f);
            float da = 9.5f / Math.max(11f, lookR);
            float la = th + da;
            lookX = lookR * sinf(la);
            lookY = 3.8f + state.y * 0.25f;
            lookZ = lookR * cosf(la);
        }
    }

    private static float sinf(float a) { return (float) Math.sin(a); }
    private static float cosf(float a) { return (float) Math.cos(a); }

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

        // ---- 1. Sky panorama dome ----
        GLES20.glUseProgram(progTex);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texMountains);
        GLES20.glUniform1i(uTexSampler, 0);
        GLES20.glUniform4f(uTexTint, 1f, 1f, 1f, 1f);
        Matrix.setIdentityM(model, 0);
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        GLES20.glUniformMatrix4fv(uTexMVP, 1, false, mvp, 0);
        panoramaMesh.bind(aTexPos, aTexUV);
        panoramaMesh.draw();

        // ---- 2. Lit static world ----
        GLES20.glUseProgram(progWorld);
        GLES20.glUniform3f(uWorldCam, camX, camY, camZ);
        GLES20.glUniform3f(uWorldLight, lightDir[0], lightDir[1], lightDir[2]);
        GLES20.glUniform2f(uWorldFogRange, 60f, 158f);
        GLES20.glUniform3f(uWorldFogColor, fogColor[0], fogColor[1], fogColor[2]);
        Matrix.setIdentityM(model, 0);
        drawLit(groundMesh, model, 1f, 1f, 1f, 1f);
        drawLit(treeMesh, model, 1f, 1f, 1f, 1f);
        drawLit(forestMesh, model, 1f, 1f, 1f, 1f);

        // ---- 3. Obstacles and stars ----
        int obCount = state.obstacles.size();
        for (int i = 0; i < obCount; i++) {
            GameState.Obstacle ob = state.obstacles.get(i);
            float ang = GameState.wrap2pi(ob.angleAbs);
            float rr = WorldBuilder.LANE_R[ob.lane];
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, rr * sinf(ang), 0f, rr * cosf(ang));
            Matrix.rotateM(model, 0, (float) Math.toDegrees(ang) + 270f, 0f, 1f, 0f);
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
            float ang = GameState.wrap2pi(s.angleAbs);
            float rr = WorldBuilder.LANE_R[s.lane];
            float bob = 1.0f + 0.10f * sinf(time * 3.2f + s.phase);
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, rr * sinf(ang), bob, rr * cosf(ang));
            Matrix.rotateM(model, 0, (time * 140f + s.phase * 60f) % 360f, 0f, 1f, 0f);
            Matrix.scaleM(model, 0, 0.82f, 0.82f, 0.82f);
            drawLit(starMesh, model, 1f, 1f, 1f, 1f);
        }

        // ---- 4. Runner ----
        float th = state.theta;
        float px = state.laneR * sinf(th);
        float pz = state.laneR * cosf(th);
        float yawDeg = (float) Math.toDegrees(th) + 90f;
        boolean rBlink = mode == MODE_PLAYING && state.invuln > 0f && !state.gameOver && (((int) (state.runTime * 11f)) & 1) == 0;
        if (!rBlink) {
            float lean, pitch, wiggle;
            if (mode == MODE_PLAYING) {
                lean = (state.laneR - state.laneTargetR) * 0.20f;
                lean = Math.max(-0.42f, Math.min(0.42f, lean));
                pitch = Math.max(-0.34f, Math.min(0.30f, -state.vy * 0.028f));
                wiggle = (float) Math.toDegrees(0.05f * sinf(state.runTime * 2.6f));
            } else {
                lean = 0.05f * sinf(time * 1.3f);
                pitch = 0f;
                wiggle = 0f;
            }
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, px, state.y, pz);
            Matrix.rotateM(model, 0, yawDeg + wiggle, 0f, 1f, 0f);
            Matrix.rotateM(model, 0, (float) Math.toDegrees(lean), 0f, 0f, 1f);
            Matrix.rotateM(model, 0, (float) Math.toDegrees(pitch), 1f, 0f, 0f);
            drawLit(runnerMesh, model, 1f, 1f, 1f, 1f);
        }

        // ---- 5. Soft blob shadow (textured, normal alpha blend) ----
        GLES20.glUseProgram(progTex);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glDepthMask(false);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texGlow);
        GLES20.glUniform1i(uTexSampler, 0);
        float shScale = 1f - Math.min(0.42f, state.y * 0.22f);
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, px, 0.05f, pz);
        Matrix.rotateM(model, 0, yawDeg, 0f, 1f, 0f);
        Matrix.scaleM(model, 0, 2.4f * shScale, 1f, 4.0f * shScale);
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        GLES20.glUniformMatrix4fv(uTexMVP, 1, false, mvp, 0);
        float shAlpha = 0.62f * (1f - Math.min(1f, state.y / 2.2f));
        GLES20.glUniform4f(uTexTint, 0.06f, 0.08f, 0.24f, shAlpha);
        shadowMesh.bind(aTexPos, aTexUV);
        shadowMesh.draw();

        // ---- 6. Additive glow sprites ----
        GLES20.glUseProgram(progTex);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texGlow);
        GLES20.glUniform1i(uTexSampler, 0);
        // star on the tree
        float glowSize = 6.2f + 0.5f * sinf(time * 2.4f);
        setBillboard(0f, WorldBuilder.STAR_Y, 0f, glowSize);
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        GLES20.glUniformMatrix4fv(uTexMVP, 1, false, mvp, 0);
        GLES20.glUniform4f(uTexTint, 1.0f, 0.80f, 0.34f, 0.80f);
        spriteMesh.bind(aTexPos, aTexUV);
        spriteMesh.draw();
        // collectible glows
        GLES20.glUniform4f(uTexTint, 1.0f, 0.78f, 0.30f, 0.55f);
        for (int i = 0; i < starCount; i++) {
            GameState.StarItem s = state.starsList.get(i);
            float rr = WorldBuilder.LANE_R[s.lane];
            float bob = 1.0f + 0.10f * sinf(time * 3.2f + s.phase);
            setBillboard(rr * sinf(GameState.wrap2pi(s.angleAbs)), bob, rr * cosf(GameState.wrap2pi(s.angleAbs)), 2.0f);
            Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
            GLES20.glUniformMatrix4fv(uTexMVP, 1, false, mvp, 0);
            spriteMesh.bind(aTexPos, aTexUV);
            spriteMesh.draw();
        }

        // ---- 7. Snowfall ----
        GLES20.glUseProgram(progSnow);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texPoint);
        GLES20.glUniform1i(uSnowTex, 0);
        GLES20.glUniformMatrix4fv(uSnowVP, 1, false, vp, 0);
        GLES20.glUniform3f(uSnowCam, camX, camY, camZ);
        GLES20.glUniform1f(uSnowTime, time);
        GLES20.glUniform1f(uSnowPointScale, pointScale);
        GLES20.glUniform1f(uSnowBox, 46f);
        snowCloud.bindPos(aSnowPos);
        snowCloud.draw();

        // ---- 8. Garland lights ----
        GLES20.glUseProgram(progLights);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texPoint);
        GLES20.glUniform1i(uLightsTex, 0);
        Matrix.setIdentityM(model, 0);
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        GLES20.glUniformMatrix4fv(uLightsMVP, 1, false, mvp, 0);
        GLES20.glUniform1f(uLightsTime, time);
        GLES20.glUniform1f(uLightsPointScale, pointScale);
        lightsCloud.bindPosColor(aLightsPos, aLightsCol);
        lightsCloud.draw();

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
