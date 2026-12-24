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
    private static final float FOG_START = 14f;
    private static final float FOG_END = 215f;
    private static final float TILT_DEG = (float) Math.toDegrees(Math.atan(WorldBuilder.SLOPE));

    // Key, reflection and shadow projection share the sky's solar coordinates.
    private static final float[] LIGHT_DIR = normalizeDir(
            sinf(Backdrop.SUN_AZ)*cosf(Backdrop.SUN_EL), sinf(Backdrop.SUN_EL),
            -cosf(Backdrop.SUN_AZ)*cosf(Backdrop.SUN_EL));
    private static final float[] SUN_COLOR = {2.35f, 1.21f, 0.52f};
    private static final float[] RIM_COLOR = {2.45f, 1.04f, 0.40f};
    private static final float[] SKY_COLOR = {0.32f, 0.50f, 1.02f};
    private static final float[] GROUND_COLOR = {0.48f, 0.32f, 0.48f};
    private static final float[] FOG_COLOR = {0.35f, 0.48f, 0.93f};
    private static final float[] FOG_SUN_COLOR = {1.65f, 0.73f, 0.52f};
    // Compress grazing shadows for readability on the downhill pitch.
    private static final float SHADOW_DX;
    private static final float SHADOW_DZ;
    private static final float SHADOW_K;

    static {
        float hx = -LIGHT_DIR[0], hz = -LIGHT_DIR[2];
        float hl = (float) Math.sqrt(hx * hx + hz * hz);
        SHADOW_DX = hx / hl;
        SHADOW_DZ = hz / hl;
        SHADOW_K = hl / LIGHT_DIR[1] * 0.36f;
    }

    private static float[] normalizeDir(float x, float y, float z) {
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[]{x / l, y / l, z / l};
    }

    private final Context ctx;
    private final GameState state;

    private int width, height, surfaceWidth, surfaceHeight;
    private SceneBuffer sceneBuffer;
    private float pointScale = 650f;

    // Programs and locations.
    private int progTrail, aTrailPos, aTrailCol, uTrailMVP, uTrailColor;
    private int progWorld, progTex, progSnow, progLights, progPowder;
    private int uWorldCurve,uLightsCurve;
    private int aWorldPos, aWorldNorm, aWorldCol, uWorldMVP, uWorldModel, uWorldCam, uWorldLight;
    private int uWorldSunColor, uWorldRimColor, uWorldSkyColor, uWorldGroundColor, uWorldFogRange, uWorldFogColor, uWorldFogSunColor, uWorldTint, uWorldSnowTex, uPiste, uWorldTime;
    private int aTexPos, aTexUV, uTexMVP, uTexSampler, uTexTint, uTexGrade;
    private int aSnowPos, uSnowVP, uSnowCam, uSnowTime, uSnowPointScale, uSnowBox, uSnowTex;
    private int aLightsPos, aLightsCol, uLightsMVP, uLightsTime, uLightsPointScale, uLightsTex;
    private int aPowderPos, aPowderInfo, uPowderVP, uPowderPointScale, uPowderTex;

    // Meshes and textures.
    private Rider rider;
    private Mesh fir, spruce, farFir, farSpruce, lodge, chalet, woolly;
    private final WorldBuilder.SideTree[][] forests = new WorldBuilder.SideTree[10][];
    private final Mesh[] slopes = new Mesh[Course.COUNT];
    private final PointCloud[] garlands = new PointCloud[Course.COUNT];
    private Mesh cable, cabin;
    private Mesh groomer, lighthouse, penguin, balloon, present;
    private Mesh treeMesh, rampMesh, boardMesh, snowmanMesh, giftRedMesh, giftTealMesh, iceMesh, starMesh;
    private TexMesh spriteMesh, shadowMesh;
    private PointCloud snowCloud, lightsCloud;
    private ShadowBatch shadowLong, shadowContact, shadowRunner;
    private SnowTrail snowTrail;
    private SnowDust snowDust;
    private int texFacade, uFacade, uTextured;
    private int texPoint, texGlow, texSnow, texPiste, texShadow, texContact;
    private Backdrop backdrop;

    // Matrices (preallocated).
    private final float[] proj = new float[16];
    private final float[] view = new float[16];
    private final float[] vp = new float[16];
    private final float[] mvp = new float[16];
    private final float[] model = new float[16];

    // Camera.
    private float camX, camY, camZ, lookX, lookY, lookZ;
    private float camSmoothX = 0f;
    private final Course course;
    private float cameraPitch, cameraTurn, fov=FOV_Y, previousS=-100;
    private final Mesh[] markers=new Mesh[4];
    private float menuAngle, timeInMenu;

    // Look.
    private float skyR = 0.20f, skyG = 0.25f, skyB = 0.55f;

    GameRenderer(Context ctx, GameState state) {
        this.ctx = ctx;
        this.state = state;
        this.course=state.course;
        this.backdrop = new Backdrop(ctx);
    }

    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        sceneBuffer = new SceneBuffer();
        initPrograms();

        for (int i=0;i<4;i++) markers[i]=new Mesh(Landmarks.marker(i>=2,(i&1)==0?-1:1));
        for (int scene=0;scene<forests.length;scene++) {
            forests[scene]=WorldBuilder.sideTrees(scene);
            MeshBuilder base=WorldBuilder.buildSlope(SHADOW_DX, SHADOW_DZ, SHADOW_K, scene, forests[scene]);
            for(int id=scene*3;id<Math.min(Course.COUNT,scene*3+3);id++) {
                MeshBuilder slope=base.copy();
                Course.bend(slope,id);
                slopes[id]=new Mesh(slope, true);
                float[][] beads=WorldBuilder.buildSideLights(forests[scene],id);
                if(beads[0].length>0) garlands[id]=new PointCloud(beads[0],beads[1],beads[0].length/3);
            }
        }
        cable = new Mesh(Cableway.line());
        cabin = new Mesh(Cableway.cabin());
        treeMesh = ModelAsset.load(ctx.getAssets(), "festive");
        fir = ModelAsset.load(ctx.getAssets(), "fir");
        spruce = ModelAsset.load(ctx.getAssets(), "spruce");
        farFir = ModelAsset.load(ctx.getAssets(), "fir_far");
        farSpruce = ModelAsset.load(ctx.getAssets(), "spruce_far");
        penguin = ModelAsset.load(ctx.getAssets(), "penguin");
        present = ModelAsset.load(ctx.getAssets(), "present");
        groomer = ModelAsset.load(ctx.getAssets(), "groomer");
        lighthouse = ModelAsset.load(ctx.getAssets(), "lighthouse");
        balloon = ModelAsset.load(ctx.getAssets(), "balloon");
        lodge = ModelAsset.load(ctx.getAssets(), "lodge");
        chalet = ModelAsset.load(ctx.getAssets(), "chalet");
        rampMesh = new Mesh(CharacterBuilder.buildRamp());
        boardMesh = new Mesh(CharacterBuilder.buildBoard());
        rider = new Rider(ctx.getAssets());
        snowmanMesh = ModelAsset.load(ctx.getAssets(), "snowman");
        woolly = ModelAsset.load(ctx.getAssets(), "woolly");
        giftRedMesh = ModelAsset.load(ctx.getAssets(), "cranberry");
        giftTealMesh = ModelAsset.load(ctx.getAssets(), "mint");
        iceMesh = new Mesh(CharacterBuilder.buildIce());
        starMesh = new Mesh(CharacterBuilder.buildStar());
        shadowMesh = makeShadowMesh();
        spriteMesh = makeSpriteMesh();
        shadowLong = new ShadowBatch(course);
        shadowContact = new ShadowBatch(course);
        shadowRunner = new ShadowBatch(course);
        snowTrail = new SnowTrail(course);
        snowDust = new SnowDust(course);

        float[][] lights = WorldBuilder.buildLights();
        lightsCloud = new PointCloud(lights[0], lights[1], lights[0].length / 3);
        snowCloud = new PointCloud(makeSnowSeeds(560), null, 560);

        texFacade = Texture.load(ctx, "textures/lighthouse.jpg", false);
        texPoint = Texture.makePointTexture();
        texGlow = Texture.makeRadialTexture(false);
        texContact = Texture.makeRadialTexture(true);
        texSnow = Texture.makeSnowDetailTexture();
        texPiste = Texture.makePisteTexture();
        texShadow = Texture.makeShadowTexture();
        skyR = Backdrop.CLEAR_R;
        skyG = Backdrop.CLEAR_G;
        skyB = Backdrop.CLEAR_B;
        backdrop.onSurfaceCreated();

        GLES20.glDisable(GLES20.GL_CULL_FACE);
        GLES20.glDepthFunc(GLES20.GL_LEQUAL);
        Log.i(TAG, "GL ready: " + GLES20.glGetString(GLES20.GL_RENDERER));
    }

    public void onSurfaceChanged(GL10 gl, int w, int h) {
        surfaceWidth = w;
        surfaceHeight = h;
        width = height = 0;
        GLES20.glViewport(0, 0, w, h);
        Log.i(TAG, "Surface " + w + "x" + h);
    }

    int renderWidth() { return width; }
    int renderHeight() { return height; }

    String renderSize() {
        return width + "x" + height + " surface=" + surfaceWidth + "x" + surfaceHeight;
    }

    private void beginScene(float scale) {
        int w = Math.round(1280 * scale), h = Math.round(720 * scale);
        sceneBuffer.resize(w, h, surfaceWidth, surfaceHeight);
        width = sceneBuffer.texture() == 0 ? surfaceWidth : w;
        height = sceneBuffer.texture() == 0 ? surfaceHeight : h;
        pointScale = height * 0.5f / (float) Math.tan(Math.toRadians(FOV_Y * 0.5f));
        sceneBuffer.begin();
    }

    private void presentScene() {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight);
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);
        GLES20.glUseProgram(progTex);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sceneBuffer.texture());
        GLES20.glUniform1i(uTexSampler, 0);
        GLES20.glUniform1f(uTexGrade, 0f);
        GLES20.glUniform4f(uTexTint, 1f, 1f, 1f, 1f);
        Matrix.setIdentityM(mvp, 0);
        Matrix.scaleM(mvp, 0, 2f, 2f, 1f);
        GLES20.glUniformMatrix4fv(uTexMVP, 1, false, mvp, 0);
        spriteMesh.bind(aTexPos, aTexUV);
        spriteMesh.draw();
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0);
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
        progTrail = link(Shaders.FLAT_VS, Shaders.FLAT_FS);
        aTrailPos = a(progTrail, "aPos");
        aTrailCol = a(progTrail, "aColor");
        uTrailMVP = u(progTrail, "uMVP");
        uTrailColor = u(progTrail, "uColor");
        progWorld = link(Shaders.WORLD_VS, Shaders.WORLD_FS);
        aWorldPos = a(progWorld, "aPos");
        aWorldNorm = a(progWorld, "aNormal");
        aWorldCol = a(progWorld, "aColor");
        uWorldMVP = u(progWorld, "uMVP");
        uWorldCurve=u(progWorld,"uCurve");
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
        uPiste = u(progWorld, "uPiste");
        uFacade = u(progWorld, "uFacade");
        uTextured = u(progWorld, "uTextured");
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
        uLightsCurve=u(progLights,"uCurve");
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

    private float roll, leadX;

    void resetRide() {
        previousS = -100;
        roll = leadX = 0;
        if (snowTrail != null) snowTrail.clear();
        if (snowDust != null) snowDust.clear();
    }

    private void updateCamera(float dt, int mode) {
        if (mode == MODE_MENU) {
            timeInMenu += dt;
            menuAngle = 3.46f + 0.15f * sinf(timeInMenu * 0.21f);
            float gy = WorldBuilder.terrainH(WorldBuilder.TREE_X, WorldBuilder.TREE_S);
            float r = 23.8f;
            camX = WorldBuilder.TREE_X + r * sinf(menuAngle);
            camZ = -WorldBuilder.TREE_S + r * cosf(menuAngle);
            camY = gy + 7.4f;
            lookX = WorldBuilder.TREE_X - r * 0.36f * cosf(menuAngle);
            lookY = gy + 6.8f;
            lookZ = -WorldBuilder.TREE_S + r * 0.36f * sinf(menuAngle);
            camSmoothX=0;
            previousS=-100;
            fov=FOV_Y;
        } else {
            float s=state.distance;
            boolean restart=previousS < -50 || s < previousS || s-previousS > 6;
            previousS=s;
            if (mode != MODE_PLAYING) dt = 0;
            float smooth = restart ? 1 : 1 - (float) Math.exp(-6f * dt);
            float follow = restart ? 1 : 1 - (float) Math.exp(-9f * dt);
            leadX += (state.vx * .10f - leadX) * follow;
            roll += (clamp(state.lean * .14f, -1.35f, 1.35f) - roll) * smooth;
            camSmoothX+=(state.x*.87f-camSmoothX)*follow;
            float camS=s-8.6f;
            float lead=11+state.speed*.28f;
            float pitch=(course.floor(state.x,s+lead)-course.floor(state.x,s-4))/(lead+4);
            float turn=(course.x(s+lead)-course.x(s-5))/(lead+5);
            cameraPitch+=(pitch-cameraPitch)*smooth;
            cameraTurn+=(turn-cameraTurn)*smooth;
            camX=camSmoothX+course.x(s)-cameraTurn*8.6f;
            float ground=course.floor(state.x,s);
            float eye=ground+3.45f-8.6f*cameraPitch+state.y*.36f;
            camY=Math.max(course.floor(camSmoothX,camS)+2.7f,eye)-.16f*state.compression();
            camZ=-camS;
            lookX=camSmoothX*.6f+state.x*.4f+leadX+course.x(s)+cameraTurn*12;
            lookY=ground+.47f+cameraPitch*11+state.y*.36f;
            lookZ=-s-12;
            fov+=(FOV_Y+clamp((state.speed-15)*.29f,0,5)-fov)*smooth;
        }
        Matrix.perspectiveM(proj,0,fov,width/(float)Math.max(1,height),.4f,480f);
    }

    private static float sinf(float a) { return (float) Math.sin(a); }
    private static float cosf(float a) { return (float) Math.cos(a); }
    private static float clamp(float v, float lo, float hi) { return v < lo ? lo : (v > hi ? hi : v); }

    // ---------------------------------------------------------------- draw

    void draw(float time, float dt, int mode, float scale) {
        beginScene(scale);
        updateCamera(dt, mode);
        if (mode == MODE_PLAYING) {
            snowTrail.update(state.x, state.distance, state.grounded && state.y <= 0.04f);
            snowDust.update(dt, state);
        }
        // Tilt the camera about its own sight line, keeping the focus point fixed.
        float bank = mode == MODE_MENU ? 0 : (float) Math.toRadians(roll);
        Matrix.setLookAtM(view, 0, camX, camY, camZ, lookX, lookY, lookZ,
                -sinf(bank), cosf(bank), 0);
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0);

        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glClearColor(skyR, skyG, skyB, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);

        float camS = -camZ;
        int kFirst = mode == MODE_MENU ? -1 : (int) Math.floor(camS / WorldBuilder.SECTION_LEN);
        int kLast = mode == MODE_MENU ? 0 : (int) Math.floor((camS + FOG_END + 8f) / WorldBuilder.SECTION_LEN);
        boolean treeVisible = mode == MODE_MENU || WorldBuilder.TREE_S > camS - 12f;
        float treeBaseY = WorldBuilder.terrainH(WorldBuilder.TREE_X, WorldBuilder.TREE_S);
        shadowLong.begin();
        shadowContact.begin();
        shadowRunner.begin();

        // ---- 1. Lit world: visible slope sections, tree, ramps, obstacles, stars, runner ----
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDisable(GLES20.GL_BLEND);
        GLES20.glDepthMask(true);
        GLES20.glUseProgram(progWorld);
        GLES20.glUniformMatrix4fv(uWorldMVP, 1, false, vp, 0);
        boundMesh = null;
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texSnow);
        GLES20.glUniform1i(uWorldSnowTex, 0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texPiste);
        GLES20.glUniform1i(uPiste, 1);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE2);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texFacade);
        GLES20.glUniform1i(uFacade, 2);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glUniform3f(uWorldCam, camX, camY, camZ);
        GLES20.glUniform3f(uWorldLight, LIGHT_DIR[0], LIGHT_DIR[1], LIGHT_DIR[2]);
        GLES20.glUniform3f(uWorldSunColor, SUN_COLOR[0], SUN_COLOR[1], SUN_COLOR[2]);
        GLES20.glUniform3f(uWorldRimColor, RIM_COLOR[0], RIM_COLOR[1], RIM_COLOR[2]);
        GLES20.glUniform3f(uWorldSkyColor, SKY_COLOR[0], SKY_COLOR[1], SKY_COLOR[2]);
        GLES20.glUniform3f(uWorldGroundColor, GROUND_COLOR[0], GROUND_COLOR[1], GROUND_COLOR[2]);
        float fogEnd=FOG_END;
        if(mode!=MODE_MENU) {
            int k=Course.index(state.distance);
            if(course.id(k)!=Course.LONG) k++;
            if(course.id(k)==Course.LONG) {
                float offset=state.distance-k*Course.LENGTH;
                float fade=clamp(Math.min((offset+115)/75,(110-offset)/90),0,1);
                fogEnd-=83*fade;
            }
        }
        GLES20.glUniform2f(uWorldFogRange, FOG_START, fogEnd);
        GLES20.glUniform3f(uWorldFogColor, FOG_COLOR[0], FOG_COLOR[1], FOG_COLOR[2]);
        GLES20.glUniform3f(uWorldFogSunColor, FOG_SUN_COLOR[0], FOG_SUN_COLOR[1], FOG_SUN_COLOR[2]);
        GLES20.glUniform1f(uWorldTime, time);

        for (int k = kFirst; k <= kLast; k++) {
            float shift = WorldBuilder.SECTION_LEN * k;
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, 0f, -WorldBuilder.SLOPE * shift, -shift);
            setCurve(uWorldCurve,k);
            drawLit(slopes[course.id(k)], model, 1f, 1f, 1f, course.scene(k)==Course.LAKE?-1f:1f,
                    k < 0 ? 0 : course.link(k).sweep);
            GLES20.glUniform3f(uWorldCurve,0,0,0);
            drawVillage(k, shift, camS, mode == MODE_MENU);
            if(course.scene(k)==Course.FORK) {
                for(int side=-1;side<=1;side+=2) {
                    float s=shift+54, x=side*2.35f;
                    Matrix.setIdentityM(model,0);
                    Matrix.translateM(model,0,x+course.x(s),course.floor(x,s),-s);
                    drawLit(markers[(side==course.link(k).riskSide?2:0)+(side>0?1:0)],model,1,1,1,1);
                }
            }
            if (course.scene(k)==Cableway.SECTION && mode!=MODE_MENU)
                drawCableway(shift + Cableway.CROSSING, camS);
        }

        if (treeVisible) {
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, WorldBuilder.TREE_X, treeBaseY, -WorldBuilder.TREE_S);
            drawLit(treeMesh, model, 1f, 1f, 1f, 1f);
            float tz = -WorldBuilder.TREE_S;
            shadowContact.addContact(WorldBuilder.TREE_X, tz, 2.5f, 2.5f);
            shadowLong.addLong(WorldBuilder.TREE_X, tz, SHADOW_DX, SHADOW_DZ,
                    13.8f * SHADOW_K, 5.6f, 1.3f, 10);
            for (int gi = 0; gi < WorldBuilder.GIFT_BOXES.length; gi++) {
                float[] g = WorldBuilder.GIFT_BOXES[gi];
                float gx2 = WorldBuilder.TREE_X + g[0];
                float gz = tz + g[1];
                float gs = g[2];
                Matrix.setIdentityM(model, 0);
                Matrix.translateM(model, 0, gx2 + course.x(-gz), WorldBuilder.terrainH(gx2, -gz) + course.lift(gx2,-gz), gz);
                Matrix.rotateM(model, 0, -TILT_DEG, 1, 0, 0);
                Matrix.rotateM(model, 0, g[3], 0, 1, 0);
                Matrix.scaleM(model, 0, gs, gs, gs);
                drawLit(gi % 3 == 2 ? present : (gi & 1) == 0 ? giftRedMesh : giftTealMesh, model, 1, 1, 1, 1);
                shadowContact.addContact(gx2, gz, 1.22f * gs, 1.22f * gs);
                shadowLong.addLong(gx2, gz, SHADOW_DX, SHADOW_DZ,
                        1.25f * gs * SHADOW_K, 0.58f * gs, 0.32f * gs, 3);
            }
        }

        int rampCount = state.ramps.size();
        for (int i = 0; i < rampCount; i++) {
            GameState.Ramp rp = state.ramps.get(i);
            if (rp.s < state.distance - 4.5f || rp.s > camS + FOG_END + 12f) continue;
            float ry = WorldBuilder.terrainH(rp.x, rp.s);
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, rp.x + course.x(rp.s), ry + course.lift(rp.x,rp.s), -rp.s);
            // Shear the local downhill axis so the deck projects onto its gameplay footprint.
            model[8] = -course.turn(rp.s);
            model[9] = -course.grade(rp.x,rp.s)-WorldBuilder.SLOPE;
            model[1] = course.bank(rp.s);
            Matrix.rotateM(model, 0, 180f, 0f, 1f, 0f);
            float k = rp.used ? 0.78f : 1f;
            drawLit(rampMesh, model, k, k, k, 1f);
            float rz = -rp.s;
            shadowContact.addContact(rp.x, rz - CharacterBuilder.RAMP_LEN * .25f,
                    CharacterBuilder.RAMP_W * .81f, CharacterBuilder.RAMP_LEN * .39f);
            shadowLong.addLong(rp.x, rz - CharacterBuilder.RAMP_LEN * .5f, SHADOW_DX, SHADOW_DZ,
                    CharacterBuilder.RAMP_H * SHADOW_K, 1.9f, 1.0f, 4);
        }

        int obCount = state.obstacles.size();
        for (int i = 0; i < obCount; i++) {
            GameState.Obstacle ob = state.obstacles.get(i);
            if (ob.s < state.distance - 3.5f || ob.s > camS + FOG_END + 12f) continue;
            float oy = WorldBuilder.terrainH(ob.x, ob.s);
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, ob.x + course.x(ob.s), oy + course.lift(ob.x,ob.s), -ob.s);
            // Keep the snowman's expression visible to approaching riders.
            float yaw = ob.type == GameState.OB_SNOWMAN ? (ob.yaw % 42f) - 21f : ob.yaw;
            if (ob.type == GameState.OB_GIFT_RED || ob.type == GameState.OB_GIFT_TEAL) {
                Matrix.rotateM(model, 0, (float)Math.toDegrees(Math.atan(course.grade(ob.x,ob.s))), 1, 0, 0);
            }
            Matrix.rotateM(model, 0, yaw, 0f, 1f, 0f);
            Matrix.scaleM(model, 0, ob.scale, ob.scale, ob.scale);
            Mesh mesh;
            switch (ob.type) {
                case GameState.OB_SNOWMAN:
                    mesh = ob.yaw < 120f ? snowmanMesh : ob.yaw < 240f ? woolly : penguin;
                    break;
                case GameState.OB_GIFT_RED: mesh = ob.yaw >= 240f ? present : giftRedMesh; break;
                case GameState.OB_GIFT_TEAL: mesh = ob.yaw >= 240f ? present : giftTealMesh; break;
                default: mesh = iceMesh; break;
            }
            drawLit(mesh, model, 1f, 1f, 1f, 1f);
            float oz = -ob.s;
            float os = ob.scale;
            float contactR, height, baseW;
            if (ob.type == GameState.OB_SNOWMAN) {
                contactR = 1.18f * os;
                height = 2.50f * os;
                baseW = 0.68f * os;
            } else if (ob.type == GameState.OB_ICE) {
                contactR = 1.20f * os;
                height = 2.20f * os;
                baseW = 0.72f * os;
            } else {
                contactR = 1.24f * os;
                height = 1.30f * os;
                baseW = 0.58f * os;
            }
            shadowContact.addContact(ob.x, oz, contactR, contactR);
            shadowLong.addLong(ob.x, oz, SHADOW_DX, SHADOW_DZ,
                    height * SHADOW_K, baseW, baseW * 0.55f, 4);
        }

        int starCount = state.starsList.size();
        for (int i = 0; i < starCount; i++) {
            GameState.StarItem s = state.starsList.get(i);
            if (s.s < camS - 8f || s.s > camS + FOG_END + 8f) continue;
            float gy = WorldBuilder.terrainH(s.x, s.s);
            float bob = 0.10f * sinf(time * 3.2f + s.phase);
            Matrix.setIdentityM(model, 0);
            float starX = s.x + course.x(s.s);
            Matrix.translateM(model, 0, starX, gy + course.lift(s.x,s.s) + s.y + bob, -s.s);
            float facing = (float)Math.toDegrees(Math.atan2(camX - starX, camZ + s.s));
            Matrix.rotateM(model, 0, facing + 24f * sinf(time * 2.5f + s.phase), 0f, 1f, 0f);
            Matrix.scaleM(model, 0, 0.96f, 0.96f, 0.96f);
            drawLit(starMesh, model, 1f, 1f, 1f, 1f);
        }

        float px = mode == MODE_MENU ? 0.1f : state.x;
        float ps = mode == MODE_MENU ? 7.4f : state.distance;
        float baseY = WorldBuilder.terrainH(px, ps) + course.lift(px,ps);
        float heading = (float)Math.toDegrees(Math.atan(course.turn(ps)));
        float py = baseY + state.y;
        // Keep the board visible throughout the brief protection after a hit.
        float pulse = mode == MODE_MENU ? 0f : Math.min(1f, state.invuln * 4f)
                * (.5f + .5f * cosf((1.8f - state.invuln) * 17f));
        float leanRad, pitchRad;
        if (mode == MODE_MENU) {
            leanRad = 0f;
            pitchRad = (float) Math.atan(WorldBuilder.SLOPE);
        } else {
            leanRad = clamp(state.lean * 0.055f, -0.5f, 0.5f);
            if (state.grounded) {
                pitchRad = -(float) Math.atan(state.groundGrade());
            } else {
                float slope = -(float) Math.atan(state.groundGrade());
                float flight = clamp(-state.vy * .03f, -.4f, .4f);
                float blend = clamp(state.y / 1.05f, 0, 1);
                pitchRad = slope + (flight - slope) * blend + state.visualSpin();
            }
        }
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, px + course.x(ps), py, -ps);
        Matrix.rotateM(model, 0, 180f, 0f, 1f, 0f);
        Matrix.rotateM(model, 0, -heading, 0, 1, 0);
        // Spin around the hips in flight, then return the pivot to the board for landing.
        float pivot = state.trickActive ? 1.12f * clamp(state.y / 0.85f, 0f, 1f) : 0f;
        Matrix.translateM(model, 0, 0, pivot, 0);
        Matrix.rotateM(model, 0, (float) Math.toDegrees(pitchRad), 1f, 0f, 0f);
        Matrix.translateM(model, 0, 0, -pivot, 0);
        if(state.grounded && mode!=MODE_MENU) Matrix.rotateM(model,0,-(float)Math.toDegrees(Math.atan(course.bank(ps))),0,0,1);
        Matrix.rotateM(model, 0, -31f - leanRad * 34f, 0f, 1f, 0f);
        // Set the carving edge on the snow instead of pushing it below the surface.
        Matrix.translateM(model, 0, 0, 0.25f * Math.abs(sinf(leanRad)), 0);
        Matrix.rotateM(model, 0, (float) Math.toDegrees(leanRad), 0f, 0f, 1f);
        drawLit(boardMesh, model, 1.45f, 1.22f, 1.02f, 1f);
        rider.update(model, state, mode == MODE_MENU ? time : state.runTime, mode == MODE_MENU);
        for (int i = 0; i < rider.meshes.length; i++) {
            drawLit(rider.meshes[i], rider.pose[i], 1.95f + pulse, 1.74f + 1.7f * pulse, 1.16f + 2.4f * pulse, 1f);
        }

        // ---- 2. Layered sunset backdrop: sky, far peaks, clouds, ridges, haze, near hills, sun bloom ----
        float bgYaw;
        float pLat, pVert;
        if (mode == MODE_MENU) {
            bgYaw = -menuAngle;
            pLat = 5.0f * sinf(menuAngle * 2.0f);
            pVert = 1.5f * sinf(menuAngle * 1.3f + 0.6f);
        } else {
            bgYaw = 0f;
            pLat = camSmoothX + leadX * 4.5f;
            pVert = state.y * 1.45f;
        }
        backdrop.draw(time, view, width / (float) Math.max(1, height), (float)Math.tan(Math.toRadians(fov*.5f)), bgYaw, pLat, pVert);

        // Runner's own cast shadow and tight contact patch fade as the rider lifts off the snow.
        float airFade = state.grounded ? 1f : 1f - Math.min(1f, state.y / 3.0f);
        shadowRunner.addLong(px, -ps, SHADOW_DX, SHADOW_DZ,
                2.45f * SHADOW_K, 0.58f, 0.30f, 4);
        float runnerShadowAlpha = 0.58f * airFade;

        // ---- 4. Long cast shadows, contact darkening and the runner's ground shadow ----
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glDepthMask(false);
        if (mode != MODE_MENU) {
            GLES20.glUseProgram(progTrail);
            GLES20.glUniformMatrix4fv(uTrailMVP, 1, false, vp, 0);
            GLES20.glUniform4f(uTrailColor, 1f, 1f, 1f, 1f);
            snowTrail.draw(aTrailPos, aTrailCol);
        }
        GLES20.glUseProgram(progTex);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texShadow);
        GLES20.glUniform1i(uTexSampler, 0);
        GLES20.glUniform1f(uTexGrade, 0f);
        if (!shadowLong.isEmpty()) {
            GLES20.glUniformMatrix4fv(uTexMVP, 1, false, vp, 0);
            GLES20.glUniform4f(uTexTint, 0.20f, 0.32f, 0.78f, 0.64f);
            shadowLong.draw(aTexPos, aTexUV);
        }
        if (!shadowRunner.isEmpty()) {
            GLES20.glUniformMatrix4fv(uTexMVP, 1, false, vp, 0);
            GLES20.glUniform4f(uTexTint, 0.20f, 0.32f, 0.78f, runnerShadowAlpha);
            shadowRunner.draw(aTexPos, aTexUV);
        }

        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texContact);
        Matrix.setIdentityM(model, 0);
        float contactY = state.grounded ? py : baseY;
        float contactPitch = (float) Math.toDegrees(Math.atan(state.groundGrade()));
        Matrix.translateM(model, 0, px + course.x(ps), contactY + 0.055f, -ps);
        Matrix.rotateM(model, 0, -heading, 0, 1, 0);
        Matrix.rotateM(model, 0, contactPitch, 1f, 0f, 0f);
        if(state.grounded && mode!=MODE_MENU) Matrix.rotateM(model,0,-(float)Math.toDegrees(Math.atan(course.bank(ps))),0,0,1);
        Matrix.rotateM(model, 0, -31f - clamp(state.lean * 0.055f, -0.5f, 0.5f) * 34f, 0f, 1f, 0f);
        Matrix.scaleM(model, 0, 1.44f, 1f, 3.65f);
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        GLES20.glUniformMatrix4fv(uTexMVP, 1, false, mvp, 0);
        GLES20.glUniform4f(uTexTint, 0.14f, 0.22f, 0.60f, 0.71f * airFade);
        shadowMesh.bind(aTexPos, aTexUV);
        shadowMesh.draw();

        if (!shadowContact.isEmpty()) {
            GLES20.glUniformMatrix4fv(uTexMVP, 1, false, vp, 0);
            GLES20.glUniform4f(uTexTint, 0.14f, 0.22f, 0.55f, 0.61f);
            shadowContact.draw(aTexPos, aTexUV);
        }

        // ---- 5. Additive glow sprites ----
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texGlow);
        spriteMesh.bind(aTexPos, aTexUV);
        for (int k = kFirst; k <= kLast; k++) {
            if (course.scene(k) == Course.LAKE && mode != MODE_MENU) {
                float s = k * Course.LENGTH + WorldBuilder.LIGHTHOUSE_S;
                if (s > camS && s < camS + 110) {
                    float glow = clamp((camS + 110 - s) / 50, 0, 1);
                    GLES20.glUniform4f(uTexTint, 1, .58f, .13f, .52f * glow);
                    windowGlow(course.x(s) - 19f, course.floor(-20, s) + 10.1f, -s + 2.2f, 5);
                }
            }
            if(course.scene(k)==Course.VILLAGE) {
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE_MINUS_SRC_ALPHA);
                for(int i=0;i<10;i++) {
                    int side=i%2==0?1:-1;
                    float x=side*(21+i%3), s=k*Course.LENGTH+13+i*14;
                    if(s<camS || s>camS+88) continue;
                    float h=course.floor(x,s)+8.4f;
                    for(int j=0;j<5;j++) {
                        float age=(time*.22f+i*.41f+j*.2f)%1;
                        GLES20.glUniform4f(uTexTint,.92f,.86f,1,.48f*(1-age));
                        windowGlow(course.x(s)+x+2.7f*age,h+6*age,-s,2+5*age);
                    }
                }
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE);
            }
            for (int side = -1; side <= 1; side += 2) {
                if (!Course.lodge(course.scene(k),side)) continue;
                float s = WorldBuilder.chaletS(side) + k * WorldBuilder.SECTION_LEN;
                float depth = mode == MODE_MENU ? camS - s : s - camS;
                if (depth < 0 || depth > 110) continue;
                float x = side * 22f;
                float y = course.floor(x,s);
                x += course.x(s);
                float strength = .86f * clamp((110 - depth) / 54f, 0, 1);
                GLES20.glUniform4f(uTexTint, 1f, .49f, .095f, strength);
                // Place halos just in front of the glazing, retaining depth occlusion.
                for (int sign = -1; sign <= 1; sign += 2) {
                    windowGlow(x + sign * 2.09f, y + 2.03f, -s + 5.09f, 6.4f);
                    windowGlow(x - side * 4.05f, y + 1.92f, -s + sign * 2.74f, 5f);
                }
                windowGlow(x, y + 4.63f, -s + 5.02f, 3.8f);
            }
        }
        if (treeVisible) {
            float glowSize = 6.2f + 0.5f * sinf(time * 2.4f);
            setBillboard(WorldBuilder.TREE_X, treeBaseY + WorldBuilder.STAR_Y, -WorldBuilder.TREE_S, glowSize);
            Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
            GLES20.glUniformMatrix4fv(uTexMVP, 1, false, mvp, 0);
            GLES20.glUniform4f(uTexTint, 1.0f, 0.80f, 0.34f, 0.85f);
            spriteMesh.draw();
        }
        GLES20.glUniform4f(uTexTint, 1.0f, 0.52f, 0.10f, 0.36f);
        for (int i = 0; i < starCount; i++) {
            GameState.StarItem s = state.starsList.get(i);
            if (s.s < camS - 8f || s.s > camS + FOG_END + 8f) continue;
            float gy = WorldBuilder.terrainH(s.x, s.s);
            float bob = 0.10f * sinf(time * 3.2f + s.phase);
            setBillboard(s.x + course.x(s.s), gy + course.lift(s.x,s.s) + s.y + bob, -s.s, 2.3f);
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
        int scene=course.scene(Course.index(state.distance));
        float local=state.distance%Course.LENGTH;
        if((scene!=Course.CAVE && scene!=Course.TUNNEL) || local<23 || local>137)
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
        for (int k = kFirst; k <= kLast; k++) {
            PointCloud sideLightsCloud = garlands[course.id(k)];
            if(sideLightsCloud==null) continue;
            sideLightsCloud.bindPosColor(aLightsPos, aLightsCol);
            float shift = WorldBuilder.SECTION_LEN * k;
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, 0f, -WorldBuilder.SLOPE * shift, -shift);
            Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
            GLES20.glUniformMatrix4fv(uLightsMVP, 1, false, mvp, 0);
            setCurve(uLightsCurve,k);
            sideLightsCloud.draw();
            GLES20.glUniform3f(uLightsCurve,0,0,0);
        }

        // Clean up state for the next frame.
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
        if (sceneBuffer.texture() != 0) presentScene();
        for (int i = 0; i < 4; i++) GLES20.glDisableVertexAttribArray(i);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0);
    }

    /** Reuse one GPU copy per species, independent of the slope's 16-bit index buffer. */
    private void setCurve(int location,int k) {
        if(k<0) GLES20.glUniform3f(location,0,0,0);
        else {
            Course.Link part=course.link(k);
            GLES20.glUniform3f(location,part.along,part.inverse,part.sweep);
        }
    }

    private void drawCableway(float s, float camS) {
        if (s<camS || s>camS+FOG_END) return;
        float center = course.x(s), base = course.lift(s) - WorldBuilder.SLOPE*s;
        Matrix.setIdentityM(model,0);
        Matrix.translateM(model,0,center,base,-s);
        drawLit(cable,model,1,1,1,1);
        for (int d=-1;d<=1;d+=2) {
            for (int j=0;j<6;j++) {
                float x = Cableway.position(j,d,state.runTime);
                Matrix.setIdentityM(model,0);
                Matrix.translateM(model,0,center+x,base+Cableway.height(x),-s+d*Cableway.LANE);
                drawLit(cabin,model,1,1,1,1);
            }
        }
    }

    private void drawLandmarks(int scene, float shift, float camS) {
        if (scene == Course.FOREST || scene == Course.RIDGE) {
            float s = shift + 106;
            if (s > camS && s < camS + FOG_END) {
                float drift = sinf(state.runTime * .45f);
                Matrix.setIdentityM(model, 0);
                Matrix.translateM(model, 0, course.x(s) - 13 + 2 * drift,
                        course.floor(0, s) + 10 + drift, -s);
                drawLit(balloon, model, 1, 1, 1, 1);
            }
        }
        if (scene != Course.FOREST && scene != Course.LAKE) return;
        boolean lake = scene == Course.LAKE;
        float s = shift + (lake ? WorldBuilder.LIGHTHOUSE_S : WorldBuilder.GROOMER_S);
        if (s < camS - 6 || s > camS + FOG_END) return;
        float x = lake ? -20 : 20;
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, course.x(s) + x, course.floor(x, s) + (lake ? 0 : .42f), -s);
        if (!lake) Matrix.rotateM(model, 0, (float)Math.toDegrees(Math.atan(course.grade(x, s))), 1, 0, 0);
        Matrix.rotateM(model, 0, lake ? 24 : -49, 0, 1, 0);
        if (lake) GLES20.glUniform1i(uTextured, 1);
        drawLit(lake ? lighthouse : groomer, model, 1, 1, 1, 1);
        if (lake) GLES20.glUniform1i(uTextured, 0);
        shadowContact.addContact(x, -s, 4, 4);
    }

    private void drawVillage(int k, float shift, float camS, boolean menu) {
        if (!menu) drawLandmarks(course.scene(k), shift, camS);
        if(course.scene(k)==Course.VILLAGE) {
            for(int i=0;i<10;i++) {
                int side=(i%2==0)?1:-1;
                float x=side*(21+i%3), s=shift+13+i*14;
                if(s<camS-8 || s>camS+FOG_END) continue;
                Matrix.setIdentityM(model,0);
                Matrix.translateM(model,0,x+course.x(s),course.floor(x,s)-.36f,-s);
                Matrix.rotateM(model,0,-side*24,0,1,0);
                drawLit(i%3==0?chalet:lodge,model,1.15f,1,.95f,1);
                shadowContact.addContact(x,-s,6,6);
            }
        }
        WorldBuilder.SideTree[] forest = forests[course.scene(k)];
        for (int i = 0; i < forest.length; i++) {
            WorldBuilder.SideTree tree = forest[i];
            float distance = shift + tree.s - camS;
            if (!menu && (distance < -5f || distance > FOG_END + 5f
                    || Math.abs(tree.x - camSmoothX) > distance * 1.65f + 14f)) continue;
            if (menu && distance > 10f) continue;
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, tree.x + course.x(shift+tree.s), tree.baseY + course.lift(tree.x,shift+tree.s) - WorldBuilder.SLOPE * shift, -tree.s - shift);
            Matrix.rotateM(model, 0, i * 137.5f, 0, 1, 0);
            boolean narrow = tree.widthK < 0.266f;
            float scale = tree.h / 9f;
            float radial = scale * tree.radialScale();
            Matrix.scaleM(model, 0, radial, scale, radial);
            Mesh conifer = narrow ? spruce : fir;
            if (Math.abs(distance) > 63f || Math.abs(tree.x)>31f) conifer = narrow ? farSpruce : farFir;
            drawLit(conifer, model, 1, 1, 1, 1);
        }
        for (int side = -1; side <= 1; side += 2) {
            if (!Course.lodge(course.scene(k),side)) continue;
            float s = WorldBuilder.chaletS(side) + shift;
            if (menu ? s > camS + 10f : s < camS - 10f || s > camS + FOG_END + 10f) continue;
            float x = side * 22f;
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, x + course.x(s), course.floor(x,s), -s);
            drawLit(side < 0 ? chalet : lodge, model, 1, 1, 1, 1);
            shadowContact.addContact(x, -s, 5.6f, 6.5f);
        }
    }

    private Mesh boundMesh;

    /** World shader applies uModel to the vertex itself, so uMVP here is the view-projection matrix. */
    private void drawLit(Mesh mesh, float[] modelMat, float tr, float tg, float tb, float ta) {
        drawLit(mesh, modelMat, tr, tg, tb, ta, 0);
    }

    private void drawLit(Mesh mesh, float[] modelMat, float tr, float tg, float tb, float ta, float sweep) {
        Matrix.multiplyMM(mvp, 0, vp, 0, modelMat, 0);
        if (!mesh.bounds.visible(mvp, sweep)) return;
        GLES20.glUniformMatrix4fv(uWorldModel, 1, false, modelMat, 0);
        GLES20.glUniform4f(uWorldTint, tr, tg, tb, ta);
        if (boundMesh != mesh) {
            mesh.bind(aWorldPos, aWorldNorm, aWorldCol);
            boundMesh = mesh;
        }
        mesh.draw(mvp, sweep);
    }

    /** Builds a camera-facing billboard matrix in {@link #model}. */
    private void windowGlow(float x, float y, float z, float size) {
        setBillboard(x, y, z, size);
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        GLES20.glUniformMatrix4fv(uTexMVP, 1, false, mvp, 0);
        spriteMesh.draw();
    }

    private void setBillboard(float x, float y, float z, float size) {
        model[0] = view[0] * size; model[1] = view[4] * size; model[2] = view[8] * size; model[3] = 0f;
        model[4] = view[1] * size; model[5] = view[5] * size; model[6] = view[9] * size; model[7] = 0f;
        model[8] = view[2] * size; model[9] = view[6] * size; model[10] = view[10] * size; model[11] = 0f;
        model[12] = x; model[13] = y; model[14] = z; model[15] = 1f;
    }
}
