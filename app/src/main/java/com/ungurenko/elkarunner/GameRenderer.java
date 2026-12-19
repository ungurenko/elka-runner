package com.ungurenko.elkarunner;

import android.content.Context;
import android.opengl.GLES20;
import android.opengl.Matrix;
import android.util.Log;

import java.util.Random;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** OpenGL ES 2.0 renderer: sunset sky, lit slope, tree, ramps, obstacles, hero, shadows, glows, snow and lights. */
final class GameRenderer {
    private static final String TAG = "Elka";
    private static final int MODE_MENU = 0;
    private static final int MODE_PLAYING = 1;

    private static final float FOV_Y = 56f;
    private static final float FOG_START = 55f;
    private static final float FOG_END = 245f;
    private static final float TILT_DEG = (float) Math.toDegrees(Math.atan(WorldBuilder.SLOPE));

    private static final float[] LIGHT_DIR = {-0.72f, 0.18f, -0.67f};
    private static final float[] SUN_COLOR = {1.65f, 1.45f, 1.08f};
    private static final float[] RIM_COLOR = {1.55f, 0.82f, 0.42f};
    private static final float[] SKY_COLOR = {0.20f, 0.28f, 0.64f};
    private static final float[] GROUND_COLOR = {0.14f, 0.18f, 0.32f};
    private static final float[] FOG_COLOR = {0.52f, 0.52f, 0.76f};
    private static final float[] FOG_SUN_COLOR = {0.98f, 0.68f, 0.56f};

    private final Context ctx;
    private final GameState state;

    private int width, height;
    private float pointScale = 650f;

    // Programs and locations.
    private int progWorld, progTex, progSnow, progLights, progPowder;
    private int aWorldPos, aWorldNorm, aWorldCol, uWorldMVP, uWorldModel, uWorldCam, uWorldLight;
    private int uWorldSunColor, uWorldRimColor, uWorldSkyColor, uWorldGroundColor, uWorldFogRange, uWorldFogColor, uWorldFogSunColor, uWorldTint, uWorldSnowTex, uWorldTime;
    private int aTexPos, aTexUV, uTexMVP, uTexSampler, uTexTint, uTexGrade;
    private int aSnowPos, uSnowVP, uSnowCam, uSnowTime, uSnowPointScale, uSnowBox, uSnowTex;
    private int aLightsPos, aLightsCol, uLightsMVP, uLightsTime, uLightsPointScale, uLightsTex;
    private int aPowderPos, aPowderInfo, uPowderVP, uPowderPointScale, uPowderTex;

    // Meshes and textures.
    private Mesh slopeMesh, treeMesh, rampMesh, runnerMesh, snowmanMesh, giftRedMesh, giftTealMesh, iceMesh, starMesh;
    private TexMesh panoramaMesh, spriteMesh, shadowMesh;
    private PointCloud snowCloud, lightsCloud, sideLightsCloud;
    private ShadowBatch shadowBatch;
    private SnowTrail snowTrail;
    private SnowDust snowDust;
    private int texMountains, texPoint, texGlow, texSnow;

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
        shadowBatch = new ShadowBatch();
        snowTrail = new SnowTrail();
        snowDust = new SnowDust();

        float[][] lights = WorldBuilder.buildLights();
        lightsCloud = new PointCloud(lights[0], lights[1], lights[0].length / 3);
        float[][] sideLights = WorldBuilder.buildSideLights();
        sideLightsCloud = new PointCloud(sideLights[0], sideLights[1], sideLights[0].length / 3);
        snowCloud = new PointCloud(makeSnowSeeds(560), null, 560);

        texMountains = Texture.load(ctx, "textures/mountains.png", true, true);
        texPoint = Texture.makePointTexture();
        texGlow = Texture.makeGlowTexture();
        texSnow = Texture.makeSnowDetailTexture();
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
        Matrix.perspectiveM(proj, 0, FOV_Y, aspect, 0.4f, 480f);
        pointScale = h * 0.5f / (float) Math.tan(Math.toRadians(FOV_Y * 0.5f));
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
        uWorldSunColor = u(progWorld, "uSunColor");
        uWorldRimColor = u(progWorld, "uRimColor");
        uWorldSkyColor = u(progWorld, "uSkyColor");
        uWorldGroundColor = u(progWorld, "uGroundColor");
        uWorldFogRange = u(progWorld, "uFogRange");
        uWorldFogColor = u(progWorld, "uFogColor");
        uWorldFogSunColor = u(progWorld, "uFogSunColor");
        uWorldTint = u(progWorld, "uTint");
        uWorldSnowTex = u(progWorld, "uSnowTex");
        uWorldTime = u(progWorld, "uTime");

        progTex = link(Shaders.TEX_VS, Shaders.TEX_FS);
        aTexPos = a(progTex, "aPos");
        aTexUV = a(progTex, "aUV");
        uTexMVP = u(progTex, "uMVP");
        uTexSampler = u(progTex, "uTex");
        uTexTint = u(progTex, "uTint");
        uTexGrade = u(progTex, "uGrade");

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

        progPowder = link(Shaders.POWDER_VS, Shaders.POWDER_FS);
        aPowderPos = a(progPowder, "aPos");
        aPowderInfo = a(progPowder, "aInfo");
        uPowderVP = u(progPowder, "uVP");
        uPowderPointScale = u(progPowder, "uPointScale");
        uPowderTex = u(progPowder, "uPointTex");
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
            float camS = state.distance - 8.6f;
            camX = camSmoothX;
            camY = WorldBuilder.terrainH(camX, camS) + 4.4f + state.y * 0.30f;
            camZ = -camS;
            float lookS = state.distance + 12f;
            lookX = camSmoothX * 0.68f + state.x * 0.32f;
            lookY = WorldBuilder.terrainH(state.x, state.distance) + 2.05f + state.y * 0.30f;
            lookZ = -lookS;
        }
    }

    private static float sinf(float a) { return (float) Math.sin(a); }
    private static float cosf(float a) { return (float) Math.cos(a); }
    private static float clamp(float v, float lo, float hi) { return v < lo ? lo : (v > hi ? hi : v); }

    // ---------------------------------------------------------------- draw

    void draw(float time, float dt, int mode) {
        updateCamera(dt, mode);
        if (mode == MODE_PLAYING) {
            snowTrail.update(state.x, state.distance, state.grounded && state.y <= 0.04f);
        }
        snowDust.update(dt, state, mode == MODE_PLAYING);
        Matrix.setLookAtM(view, 0, camX, camY, camZ, lookX, lookY, lookZ, 0f, 1f, 0f);
        if (mode != MODE_MENU) {
            Matrix.rotateM(view, 0, -state.vx * 0.20f, 0f, 0f, 1f);
        }
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0);

        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glClearColor(skyR, skyG, skyB, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);

        float camS = -camZ;
        int kFirst = (int) Math.floor(camS / WorldBuilder.SECTION_LEN);
        int kLast = (int) Math.floor((camS + FOG_END + 8f) / WorldBuilder.SECTION_LEN);
        boolean treeVisible = mode == MODE_MENU || WorldBuilder.TREE_S > camS - 12f;
        float treeBaseY = WorldBuilder.terrainH(WorldBuilder.TREE_X, WorldBuilder.TREE_S);
        shadowBatch.begin();

        // ---- 1. Sky panorama dome ----
        GLES20.glUseProgram(progTex);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texMountains);
        GLES20.glUniform1i(uTexSampler, 0);
        GLES20.glUniform1f(uTexGrade, 1f);
        GLES20.glUniform4f(uTexTint, 1f, 1f, 1f, 1f);
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, camX, camY, camZ);
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        GLES20.glUniformMatrix4fv(uTexMVP, 1, false, mvp, 0);
        panoramaMesh.bind(aTexPos, aTexUV);
        panoramaMesh.draw();

        // ---- 2. Sun halo in the sky, aligned with the key light ----
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE);
        GLES20.glDepthMask(false);
        GLES20.glUniform1f(uTexGrade, 0f);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texGlow);
        setBillboard(camX + LIGHT_DIR[0] * 160f, camY + LIGHT_DIR[1] * 160f, camZ + LIGHT_DIR[2] * 160f, 96f);
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        GLES20.glUniformMatrix4fv(uTexMVP, 1, false, mvp, 0);
        GLES20.glUniform4f(uTexTint, 1.0f, 0.72f, 0.48f, 0.46f);
        spriteMesh.bind(aTexPos, aTexUV);
        spriteMesh.draw();

        // ---- 3. Lit world: visible slope sections, tree, ramps, obstacles, stars, runner ----
        GLES20.glDisable(GLES20.GL_BLEND);
        GLES20.glDepthMask(true);
        GLES20.glUseProgram(progWorld);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texSnow);
        GLES20.glUniform1i(uWorldSnowTex, 0);
        GLES20.glUniform3f(uWorldCam, camX, camY, camZ);
        GLES20.glUniform3f(uWorldLight, LIGHT_DIR[0], LIGHT_DIR[1], LIGHT_DIR[2]);
        GLES20.glUniform3f(uWorldSunColor, SUN_COLOR[0], SUN_COLOR[1], SUN_COLOR[2]);
        GLES20.glUniform3f(uWorldRimColor, RIM_COLOR[0], RIM_COLOR[1], RIM_COLOR[2]);
        GLES20.glUniform3f(uWorldSkyColor, SKY_COLOR[0], SKY_COLOR[1], SKY_COLOR[2]);
        GLES20.glUniform3f(uWorldGroundColor, GROUND_COLOR[0], GROUND_COLOR[1], GROUND_COLOR[2]);
        GLES20.glUniform2f(uWorldFogRange, FOG_START, FOG_END);
        GLES20.glUniform3f(uWorldFogColor, FOG_COLOR[0], FOG_COLOR[1], FOG_COLOR[2]);
        GLES20.glUniform3f(uWorldFogSunColor, FOG_SUN_COLOR[0], FOG_SUN_COLOR[1], FOG_SUN_COLOR[2]);
        GLES20.glUniform1f(uWorldTime, time);

        for (int k = kFirst; k <= kLast; k++) {
            float shift = WorldBuilder.SECTION_LEN * k;
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, 0f, -WorldBuilder.SLOPE * shift, -shift);
            drawLit(slopeMesh, model, 1f, 1f, 1f, 1f);
        }

        if (mode == MODE_PLAYING) {
            Matrix.setIdentityM(model, 0);
            GLES20.glUniformMatrix4fv(uWorldMVP, 1, false, vp, 0);
            GLES20.glUniformMatrix4fv(uWorldModel, 1, false, model, 0);
            GLES20.glUniform4f(uWorldTint, 1f, 1f, 1f, 1f);
            snowTrail.draw(aWorldPos, aWorldNorm, aWorldCol);
        }

        if (treeVisible) {
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, WorldBuilder.TREE_X, treeBaseY, -WorldBuilder.TREE_S);
            drawLit(treeMesh, model, 1f, 1f, 1f, 1f);
            shadowBatch.addEllipse(WorldBuilder.TREE_X, treeBaseY + 0.07f, -WorldBuilder.TREE_S, 9.5f, 9.5f);
        }

        int rampCount = state.ramps.size();
        for (int i = 0; i < rampCount; i++) {
            GameState.Ramp rp = state.ramps.get(i);
            if (rp.s < camS - 10f || rp.s > camS + FOG_END + 12f) continue;
            float ry = WorldBuilder.terrainH(rp.x, rp.s);
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, rp.x, ry, -rp.s);
            Matrix.rotateM(model, 0, 180f, 0f, 1f, 0f);
            Matrix.rotateM(model, 0, TILT_DEG, 1f, 0f, 0f);
            float k = rp.used ? 0.78f : 1f;
            drawLit(rampMesh, model, k, k, k, 1f);
            shadowBatch.addEllipse(rp.x, ry + 0.06f, -rp.s,
                    CharacterBuilder.RAMP_W * 0.62f, CharacterBuilder.RAMP_LEN * 0.60f);
        }

        int obCount = state.obstacles.size();
        for (int i = 0; i < obCount; i++) {
            GameState.Obstacle ob = state.obstacles.get(i);
            if (ob.s < camS - 10f || ob.s > camS + FOG_END + 12f) continue;
            float oy = WorldBuilder.terrainH(ob.x, ob.s);
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, ob.x, oy, -ob.s);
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
            shadowBatch.addEllipse(ob.x, oy + 0.06f, -ob.s, 0.95f * ob.scale, 0.85f * ob.scale);
        }

        int starCount = state.starsList.size();
        for (int i = 0; i < starCount; i++) {
            GameState.StarItem s = state.starsList.get(i);
            if (s.s < camS - 8f || s.s > camS + FOG_END + 8f) continue;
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

        // ---- 4. Soft blob shadows (runner + batched contact shadows for props) ----
        GLES20.glUseProgram(progTex);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glDepthMask(false);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texGlow);
        GLES20.glUniform1i(uTexSampler, 0);
        GLES20.glUniform1f(uTexGrade, 0f);
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, px, baseY + 0.07f, -ps);
        Matrix.rotateM(model, 0, -TILT_DEG, 1f, 0f, 0f);
        Matrix.scaleM(model, 0, 2.4f, 1f, 4.0f);
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        GLES20.glUniformMatrix4fv(uTexMVP, 1, false, mvp, 0);
        float shAlpha = 0.62f * (1f - Math.min(1f, state.y / 3.0f));
        GLES20.glUniform4f(uTexTint, 0.06f, 0.08f, 0.24f, shAlpha);
        shadowMesh.bind(aTexPos, aTexUV);
        shadowMesh.draw();

        if (!shadowBatch.isEmpty()) {
            GLES20.glUniformMatrix4fv(uTexMVP, 1, false, vp, 0);
            GLES20.glUniform4f(uTexTint, 0.05f, 0.06f, 0.16f, 0.50f);
            shadowBatch.draw(aTexPos, aTexUV);
        }

        // ---- 5. Additive glow sprites ----
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texGlow);
        spriteMesh.bind(aTexPos, aTexUV);
        if (treeVisible) {
            float glowSize = 6.2f + 0.5f * sinf(time * 2.4f);
            setBillboard(WorldBuilder.TREE_X, treeBaseY + WorldBuilder.STAR_Y, -WorldBuilder.TREE_S, glowSize);
            Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
            GLES20.glUniformMatrix4fv(uTexMVP, 1, false, mvp, 0);
            GLES20.glUniform4f(uTexTint, 1.0f, 0.80f, 0.34f, 0.85f);
            spriteMesh.draw();
        }
        GLES20.glUniform4f(uTexTint, 1.0f, 0.78f, 0.30f, 0.62f);
        for (int i = 0; i < starCount; i++) {
            GameState.StarItem s = state.starsList.get(i);
            if (s.s < camS - 8f || s.s > camS + FOG_END + 8f) continue;
            float gy = WorldBuilder.terrainH(s.x, s.s);
            float bob = 0.10f * sinf(time * 3.2f + s.phase);
            setBillboard(s.x, gy + s.y + bob, -s.s, 2.3f);
            Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
            GLES20.glUniformMatrix4fv(uTexMVP, 1, false, mvp, 0);
            spriteMesh.draw();
        }

        // ---- 5.5. Snow powder from turns and landings ----
        if (!snowDust.isEmpty()) {
            GLES20.glUseProgram(progPowder);
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
            GLES20.glDepthMask(false);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texGlow);
            GLES20.glUniform1i(uPowderTex, 0);
            GLES20.glUniformMatrix4fv(uPowderVP, 1, false, vp, 0);
            GLES20.glUniform1f(uPowderPointScale, pointScale);
            snowDust.draw(aPowderPos, aPowderInfo);
        }

        // ---- 6. Snowfall ----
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

        // ---- 7. Garland lights ----
        GLES20.glUseProgram(progLights);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texPoint);
        GLES20.glUniform1i(uLightsTex, 0);
        GLES20.glUniform1f(uLightsTime, time);
        GLES20.glUniform1f(uLightsPointScale, pointScale);
        if (treeVisible) {
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, WorldBuilder.TREE_X, treeBaseY, -WorldBuilder.TREE_S);
            Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
            GLES20.glUniformMatrix4fv(uLightsMVP, 1, false, mvp, 0);
            lightsCloud.bindPosColor(aLightsPos, aLightsCol);
            lightsCloud.draw();
        }
        sideLightsCloud.bindPosColor(aLightsPos, aLightsCol);
        for (int k = kFirst; k <= kLast; k++) {
            float shift = WorldBuilder.SECTION_LEN * k;
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, 0f, -WorldBuilder.SLOPE * shift, -shift);
            Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
            GLES20.glUniformMatrix4fv(uLightsMVP, 1, false, mvp, 0);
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
