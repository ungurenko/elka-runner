package com.ungurenko.elkarunner;

import java.util.Random;

/** Builds static geometry: endless slope sections, big tree, side forest, garland lights. */
final class WorldBuilder {
    static final float SLOPE = 0.16f;
    static final float HALF_WIDTH = 15f;
    static final float SECTION_LEN = Course.LENGTH;
    static final float START_S = 12f;
    static final float TREE_X = 0f, TREE_S = 0f;
    static final float GROOMER_S = 57f, LIGHTHOUSE_S = 64f;
    static final float STAR_Y = 13.7f;

    private static final float SIDE_WIDTH = 30f;
    private static final float SIDE_RISE = 12f;
    private static final float BERM_H = 0.84f;

    // Edge snowdrifts: {x, s, halfWidthX, halfWidthS, height}. Periodic in s with SECTION_LEN.
    private static final float[][] DRIFTS = makeDrifts();
    static final float[][] GIFT_BOXES = makeGiftBoxes();

    private WorldBuilder() {}

    private static float smoothstep(float e0, float e1, float x) {
        float t = (x - e0) / (e1 - e0);
        if (t < 0f) return 0f;
        if (t > 1f) return 1f;
        return t * t * (3f - 2f * t);
    }

    private static float[][] makeDrifts() {
        Random rnd = new Random(41);
        int perSide = 15;
        float[][] d = new float[perSide * 2][];
        int k = 0;
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < perSide; i++) {
                float s = (i + 0.5f) * (SECTION_LEN / perSide) + (rnd.nextFloat() - 0.5f) * 6f;
                float ax = 16.95f + rnd.nextFloat() * 1.6f;
                float sx = 1.35f + rnd.nextFloat() * 0.6f;
                float ss = 2.3f + rnd.nextFloat() * 1.6f;
                float h = 0.38f + rnd.nextFloat() * 0.47f;
                d[k++] = new float[]{side * ax, s, sx, ss, h};
            }
        }
        return d;
    }

    /** Absolute surface height at cross position x and path position s. */
    static float terrainH(float x, float s) {
        return -SLOPE * s + hills(x, s) + drifts(x, s) + sideRise(x) + edgeBerm(x);
    }

    // Small loose-snow drifts along the piste edges; the groomed centre stays perfectly flat.
    private static float drifts(float x, float s) {
        s -= (float)Math.floor(s / SECTION_LEN) * SECTION_LEN;
        float sum = 0f;
        float half = SECTION_LEN * 0.5f;
        for (int i = 0; i < DRIFTS.length; i++) {
            float[] d = DRIFTS[i];
            float dx = (x - d[0]) / d[2];
            if (dx * dx >= 1f) continue;
            float ds = s - d[1];
            if (ds > half) ds -= SECTION_LEN;
            else if (ds < -half) ds += SECTION_LEN;
            ds /= d[3];
            float r2 = dx * dx + ds * ds;
            if (r2 < 1f) {
                float f = 1f - r2;
                sum += d[4] * f * f;
            }
        }
        return sum;
    }

    // Periodic in s with period SECTION_LEN, bounded by 0.55 m; faded out on the groomed piste.
    private static float hills(float x, float s) {
        float k = smoothstep(11.5f, 26.0f, Math.abs(x));
        if (k <= 0f) return 0f;
        double ph = 2.0 * Math.PI * s / SECTION_LEN;
        double tilt = 0.18 * Math.sin(x * 0.16) + 0.07 * Math.sin(x * 0.33);
        return k * (0.34f * (float) Math.sin(3.0 * ph + tilt)
                + 0.21f * (float) Math.sin(5.0 * ph - 0.8 * tilt));
    }

    // Side walls of the valley: rise up to 12 m at |x| = 45 and stay flat beyond.
    private static float sideRise(float x) {
        float t = Math.abs(x) - HALF_WIDTH;
        if (t <= 0f) return 0f;
        float u = Math.min(1f, t / SIDE_WIDTH);
        return u * u * SIDE_RISE;
    }

    // Snow berm along the play edge, zero inside gameplay bounds (|x| <= 14.4).
    private static float edgeBerm(float x) {
        float t = Math.abs(x);
        if (t <= 15f || t >= 17.0f) return 0f;
        if (t <= 16f) {
            float v = t - 15f;
            return BERM_H * (0.5f - 0.5f * (float) Math.cos(Math.PI * v));
        }
        float v = t - 16f;
        return BERM_H * (0.5f + 0.5f * (float) Math.cos(Math.PI * v));
    }

    private static void slopeColor(float x, float s, float[] c) {
        double ph = 2.0 * Math.PI * s / SECTION_LEN;
        float ax = Math.abs(x);
        float r, g, b;
        if (ax <= HALF_WIDTH) {
            // Groomed velvet piste: base #E5E8F2; loose snow is a touch whiter at the edges.
            float edge = smoothstep(10.5f, 14.4f, ax);
            float v = 0.985f + 0.015f * (float) Math.sin(x * 0.21f + 2.0 * ph);
            r = (0.898f + 0.030f * edge) * v;
            g = (0.910f + 0.026f * edge) * v;
            b = (0.949f + 0.036f * edge) * v;
        } else {
            // Natural snow and side slopes.
            float m = 0.95f + 0.05f * (float) Math.sin(ax * 0.33f - 5.0 * ph);
            r = 0.91f * m;
            g = 0.94f * m;
            b = 0.99f * m;
        }
        float berm = edgeBerm(x);
        if (berm > 0.05f && ax < 18f) {
            float t = Math.min(1f, berm / BERM_H) * 0.6f;
            r += (0.96f - r) * t;
            g += (0.98f - g) * t;
            b += (1.0f - b) * t;
        }
        c[0] = Math.min(1f, r);
        c[1] = Math.min(1f, g);
        c[2] = Math.min(1f, b);
    }

    private static float cloudShade(float shade,float cloud,float s) {
        float sky=.46f*smoothstep(-.42f,.98f,cloud);
        return sky+(shade-sky)*smoothstep(0,8,Math.min(s,SECTION_LEN-s));
    }

    private static float ravine(float x, float s) {
        float gap = smoothstep(25,49,s)*(1-smoothstep(113,136,s));
        float drop = smoothstep(16,19,Math.abs(x))*(1-smoothstep(41,58,Math.abs(x)));
        return gap*drop*26f;
    }

    private static void bridge(MeshBuilder b) {
        for (int side : new int[]{-1,1}) {
            float x=side*16.65f;
            for (int j=0;j<=22;j++) {
                float s=36+j*4, y=-SLOPE*s;
                boolean tower = j==3 || j==19;
                b.gloss(.12f);
                b.box(x,y-.8f,-s,.52f,6,.6f,.25f,.095f,.055f);
                if (tower) {
                    b.box(x,y+3,-s,1.1f,17,1.25f,.52f,.095f,.04f);
                    for (int h : new int[]{2,7,10}) b.box(x,y+h,-s,1.27f,.47f,1.38f,.06f,.105f,.18f);
                    b.gloss(.2f);
                    b.box(x,y+11.5f,-s,1.48f,.42f,1.6f,1,1,1);
                    if (side==1) {
                        b.gloss(.1f);
                        b.beam(-x,y+10,-s,x,y+10,-s,1.1f,1.05f,.53f,.12f,.048f);
                        b.gloss(.2f);
                        b.beam(-x,y+10.66f,-s,x,y+10.66f,-s,1.3f,.33f,1,1,1);
                        for (int a=-14;a<=14;a+=2) {
                            b.gloss(1);
                            b.sphere(a,y+9.32f,-s,.16f,.21f,.16f,8,4,1,.65f,.14f);
                        }
                    }
                }
                b.gloss(1);
                b.box(x,y+2.25f,-s,.34f,.41f,.34f,1,.58f,.08f);
                if (j==22) break;
                float z=-s, next=y-4*SLOPE;
                b.gloss(.1f);
                for(float h:new float[]{.78f,1.77f})
                    b.beam(x,y+h,z,x,next+h,z-4,.27f,.34f,.55f,.19f,.065f);
                b.gloss(.21f);
                b.beam(x,y+2,z,x,next+2,z-4,.38f,.17f,1,1,1);
                b.gloss(.15f);
                b.beam(x,y+cable(j),z,x,next+cable(j+1),z-4,.21f,.21f,.055f,.095f,.14f);
                b.beam(x,y+1.9f,z,x,y+cable(j),z,.09f,.09f,.16f,.22f,.33f);
            }
        }
    }

    private static float cable(int j) {
        if(j<3 || j>19) return 11f-2.8f*(Math.abs(j-11)-8);
        float u=(j-11)/8f;
        return 3.2f+7.8f*u*u;
    }

    /** One repeating slope section, s in [0, SECTION_LEN], forward = -Z. */
    static MeshBuilder buildSlope(float shadowX, float shadowZ, float lengthScale, int section, SideTree[] trees) {
        MeshBuilder b = new MeshBuilder();
        int rows = 161;
        float ds = SECTION_LEN / (rows - 1);
        int cols = 121;
        float[] col = new float[3];
        float e = 0.25f;

        // Negative gloss selects the groomed terrain material.
        b.gloss(-0.18f);
        for (int i = 0; i < rows; i++) {
            float s = i * ds;
            for (int j = 0; j < cols; j++) {
                float x = j - cols / 2;
                float y = terrainH(x, s);
                float hx = (terrainH(x + e, s) - terrainH(x - e, s)) / (2f * e);
                float hs = (terrainH(x, s + e) - terrainH(x, s - e)) / (2f * e);
                if (section==1) {
                    y -= ravine(x,s);
                    hx -= (ravine(x+e,s)-ravine(x-e,s))/(2*e);
                    hs -= (ravine(x,s+e)-ravine(x,s-e))/(2*e);
                }
                if(section==Course.RIDGE) {
                    float edge=smoothstep(11,26,Math.abs(x))*Course.blend(s);
                    y-=edge*46;
                    hx-=Math.signum(x)*edge*(1-edge)*12;
                }
                float nx = -hx, ny = 1f, nz = hs;
                float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                nx /= nl; ny /= nl; nz /= nl;
                slopeColor(x, s, col);
                // Bake the static forest shadow into the actual snow surface. Wrap the
                // distance along the run so the light joins across repeating sections.
                float shade = 0;
                for (SideTree tree : trees) {
                    float dx = x - tree.x;
                    float dz = tree.s - s;
                    dz -= Math.round(dz / SECTION_LEN) * SECTION_LEN;
                    float along = dx*shadowX + dz*shadowZ;
                    float radius = tree.h * tree.widthK;
                    float t = along / (tree.h * lengthScale);
                    if (along < -radius || t > 1) continue;
                    float across = Math.abs(dx*shadowZ - dz*shadowX);
                    float width = radius * (1.1f - 0.72f*t);
                    float coverage = (1 - smoothstep(0.25f*width, width, across))
                            * smoothstep(-radius, 0, along) * (1 - smoothstep(0, 1, t));
                    shade = Math.max(shade, coverage);
                }
                // Broad breaks in cloud cover. Integer harmonics keep section joins seamless.
                double phase = s * 2 * Math.PI / SECTION_LEN;
                float cloud = (float)(Math.sin(phase*3 + x*.19) + .43*Math.sin(phase*7 - x*.08));
                shade = Math.max(shade, .46f * smoothstep(-.42f, .98f, cloud));
                float cover = smoothstep(70,132,s)*(section==0?1:0)
                        + (section==1 ? 1-smoothstep(0,39,s) : 0)
                        + (section==3 ? smoothstep(5,35,s)*(1-smoothstep(74,120,s)) : 0);
                shade = Math.max(shade,cover*(.58f+.26f*cloud));
                if (section == 1) {
                    if (Math.abs(x) > 16) shade = Math.max(shade, ravine(x,s) * .035f);
                    // The two bridge portals cast parallel bands across the deck.
                    float caster = s + 10f * lengthScale * shadowZ;
                    float band = Math.min(Math.abs(caster - 48f), Math.abs(caster - 112f));
                    float deck = 1f - smoothstep(15f, 17f, Math.abs(x - 10f * lengthScale * shadowX));
                    shade = Math.max(shade, deck * .84f * (1f - smoothstep(.5f, 2.6f, band)));
                }
                // Only local trees contribute to the bake. Fade to a common seam.
                shade = cloudShade(shade,cloud,s);
                col[0] *= 1f - shade * 0.37f;
                col[1] *= 1f - shade * 0.27f;
                col[2] *= 1f - shade * 0.07f;
                if(section==Course.LAKE) {
                    float frost=Course.blend(s)*(1-smoothstep(12,18,Math.abs(x)));
                    col[0]*=1-.69f*frost;
                    col[1]*=1-.22f*frost;
                }
                if(section==Course.CAVE || section==Course.TUNNEL) {
                    float dark=Course.blend(s)*.58f;
                    col[0]*=1-dark;
                    col[1]*=1-dark*.64f;
                }
                b.vertex(x, y, -s, nx, ny, nz, col[0], col[1], col[2], 1f);
            }
        }
        for (int i = 0; i < rows - 1; i++) {
            for (int j = 0; j < cols - 1; j++) {
                int p00 = i * cols + j;
                int p01 = p00 + 1;
                int p10 = p00 + cols;
                int p11 = p10 + 1;
                b.quad(p00, p01, p11, p10);
            }
        }

        if (section==1) bridge(b);
        if (section==0 || section==3) for (int side : new int[]{-1, 1}) {
            for (int k = 0; k < 3; k++) fence(b, side, 11 + 50*k + (side > 0 ? 12 : 0));
        }
        // Clusters sit outside the steering envelope, with openings at both lodges.
        Landmarks.add(b,section);
        Random rnd = new Random(37+section);
        if(section!=Course.RIDGE && section!=Course.CAVE && section!=Course.TUNNEL)
        for (int side : new int[]{-1,1}) {
            for (int i=0;i<8;i++) {
                float s = 9+i*20+side*3;
                if (section==1 && s>20 && s<140) continue;
                if (Course.lodge(section,side) && Math.abs(s-chaletS(side))<10) continue;
                if (section==2 && s>14 && s<145) {
                    float cliff=7+rnd.nextFloat()*7;
                    outcrop(b,rnd,side*(21+cliff),s,cliff);
                    for (int j=0;j<4;j++) {
                        float r=2+rnd.nextFloat()*2;
                        outcrop(b,rnd,side*(20+r+rnd.nextFloat()*2),s-7+j*4,r);
                    }
                    outcrop(b,rnd,side*(23+cliff),s+7,cliff*.9f);
                    outcrop(b,rnd,side*22,s-4,4);
                }
                if (clearing(section, side, s)) continue;
                float r = 1.15f+rnd.nextFloat()*1.5f;
                float x = side*(18.1f+r+rnd.nextFloat()*2);
                outcrop(b,rnd,x,s,r);
                outcrop(b,rnd,x-side*r*.8f,s+r,r*.61f);
                outcrop(b,rnd,x-side*r*.68f,s-r*1.1f,r*.42f);
            }
            for (int i=0;i<18;i++) {
                float s = 4+i*8.7f+rnd.nextFloat()*3;
                if (section==1 && s>24 && s<136) continue;
                if (clearing(section, side, s)) continue;
                float x = side*(17.35f+rnd.nextFloat()*1.4f);
                b.gloss(.19f);
                b.sphere(x,terrainH(x,s)-.36f,-s,1.3f+rnd.nextFloat(),.91f+rnd.nextFloat()*.62f,
                        1.9f+rnd.nextFloat()*1.1f,10,6,.91f,.96f,1);
            }
            for (int i=0;i<8;i++) {
                if (section==1 && i>0 && i<7) continue;
                float x = side*15.85f, s = 8+i*20;
                if (clearing(section, side, s)) continue;
                float y = terrainH(x,s);
                b.gloss(.26f);
                b.cylinder(x,y-.35f,-s,.083f,.067f,1.95f,8,.032f,.13f,.24f);
                b.cylinder(x,y+.84f,-s,.091f,.091f,.20f,8,1,.95f,.84f);
                b.cylinder(x,y+1.21f,-s,.10f,.10f,.42f,8,1,.17f,.035f);
                b.gloss(1);
                b.cylinder(x,y+1.63f,-s,.11f,.09f,.12f,8,1,.64f,.17f);
            }
        }
        if (b.vertexCount()>65535) throw new IllegalStateException("Slope exceeds 16-bit index range");
        return b;
    }

    // Irregular slate faces and a continuous, overhanging snow cap.
    private static void outcrop(MeshBuilder b, Random rnd, float x, float s, float radius) {
        float y = terrainH(x,s);
        float[] width = {1.12f,1,.82f,.9f,.77f,.35f,0};
        float lean = .26f * (float)Math.sin(s * .53f + x);
        float capDepth = .65f + .35f * (float)Math.cos(x * .72f);
        float[] height = {-.68f,.36f,.81f,.82f,1.04f,1.14f,1.16f};
        float[] shade = {.095f,.18f,.24f,.83f,.96f,1,1};
        float rise = radius*(.85f+rnd.nextFloat()*.6f);
        if (radius>6) rise *= 1.24f + .32f * (float)Math.sin(x + s*.32f);
        int start = b.vertexCount();
        for (int i=0;i<9;i++) {
            double a = i*Math.PI*2/9 + x*.31;
            float dx=(float)Math.cos(a), dz=(float)Math.sin(a);
            float r=radius*(.75f+rnd.nextFloat()*.41f);
            float cut=rnd.nextFloat()*.27f;
            for (int j=0;j<width.length;j++) {
                boolean cap = j>=3;
                float h = height[j] - (j==6?0:cut*width[j]);
                if (cap) h -= (height[j] - .82f) * (1f - capDepth);
                float reach = r * width[j];
                if (j == 1) reach *= .94f + .17f * (float)Math.sin(3*a + s);
                float t = shade[j] * (cap ? 1f : .68f+cut*1.6f);
                b.gloss(cap?.21f:.09f);
                b.vertex(x+dx*reach+lean*radius*height[j],y+h*rise,-s+dz*reach*1.18f,
                        dx*width[j],cap?(j==3?.08f:1):.16f,dz*width[j],
                        t,cap?t:t*1.23f,cap?1:t*1.65f,1);
            }
        }
        for (int i=0;i<9;i++) {
            for (int j=0;j<6;j++) {
                int p=start+7*i+j, q=start+7*((i+1)%9)+j;
                if (j < 2) {
                    slateFace(b, p, q);
                } else {
                    b.quad(p,p+1,q+1,q);
                }
            }
        }
    }

    // Split the rock normals along ridges, keeping the snow cap smooth.
    private static void slateFace(MeshBuilder b, int p, int q) {
        float[] pos = b.posArray(), col = b.colArray();
        int a = 3*p, c = 3*q;
        float ux = pos[a+3]-pos[a], uy = pos[a+4]-pos[a+1], uz = pos[a+5]-pos[a+2];
        float vx = pos[c]-pos[a], vy = pos[c+1]-pos[a+1], vz = pos[c+2]-pos[a+2];
        float nx = uy*vz-uz*vy, ny = uz*vx-ux*vz, nz = ux*vy-uy*vx;
        float weight = .62f / (float)Math.sqrt(nx*nx + ny*ny + nz*nz);
        float[] normals = b.normArray();
        int first = b.vertexCount();
        b.gloss(.06f);
        for (int v : new int[]{p,p+1,q+1,q}) {
            int i = 3*v;
            float t = col[4*v];
            b.vertex(pos[i], pos[i+1], pos[i+2],
                    weight*nx + .38f*normals[i], weight*ny + .38f*normals[i+1],
                    weight*nz + .38f*normals[i+2], t*1.22f, t*1.26f, t*1.45f, 1);
        }
        b.quad(first,first+1,first+2,first+3);
    }

    private static boolean clearing(int scene, int side, float s) {
        return (scene == Course.FOREST && side > 0 && Math.abs(s - GROOMER_S) < 8)
                || (scene == Course.LAKE && side < 0 && Math.abs(s - LIGHTHOUSE_S) < 9);
    }

    static float chaletS(int side) { return side < 0 ? 61f : 115f; }

    private static void fence(MeshBuilder b, int side, float start) {
        float x = 16.25f * side;
        for (int i = 0; i <= 6; i++) {
            float s = start + i*3, y = terrainH(x, s);
            b.gloss(0.1f);
            b.box(x, y+0.53f, -s, 0.26f, 1.56f, 0.26f, 0.34f, 0.14f, 0.10f);
            b.gloss(0.22f);
            b.box(x, y+1.36f, -s, 0.34f, 0.15f, 0.34f, 1, 1, 1);
            if (i == 6) break;
            float next = terrainH(x, s+3);
            b.gloss(0.08f);
            for (float h : new float[]{0.47f, 1.06f}) {
                b.beam(x, y+h, -s, x, next+h, -s-3, 0.18f, 0.22f, 0.50f, 0.21f, 0.11f);
            }
            b.gloss(0.2f);
            b.beam(x, y+1.21f, -s, x, next+1.21f, -s-3, 0.23f, 0.12f, 1, 1, 1);
        }
    }

    static final class SideTree {
        float x, s, h, widthK, baseY;
        float radialScale() { return widthK / (widthK < .266f ? .245f : .289f); }
    }

    static SideTree[] sideTrees(int section) {
        Random rnd = new Random(23+section);
        int count=switch(section) {
            case Course.RIDGE -> 0;
            case Course.CAVE, Course.TUNNEL -> 12;
            case Course.GORGE, Course.VILLAGE, Course.LAKE -> 52;
            default -> 124;
        };
        SideTree[] trees = new SideTree[count];
        for (int i = 0; i < trees.length; i++) {
            SideTree t = new SideTree();
            boolean left = (i % 2) == 0;
            float ax = 18.8f + rnd.nextFloat() * (i < 22 ? 6f : 29f);
            t.x = left ? -ax : ax;
            t.s = i < 22 ? 6f + (i / 2) * 14.5f + rnd.nextFloat() * 5f : 6f + rnd.nextFloat() * (SECTION_LEN - 12f);
            t.h = 5.2f + rnd.nextFloat() * 7.6f;
            t.widthK = 0.225f + rnd.nextFloat() * 0.095f;
            if (i>=52) {
                float start = section==0 ? 79 : 1;
                float length = section==0 ? 80 : section==1 ? 32 : 91;
                t.s = start + length*((i-52)/2+rnd.nextFloat())/36;
                t.x = (left?-1:1)*(i%6<2 ? 19+rnd.nextFloat()*2 : 23+rnd.nextFloat()*17);
                // Offset the two banks and break the canopy into groups with clearings.
                float grove = .5f + .5f * (float)Math.sin(t.s * .23f + (left ? 0f : 2.4f));
                t.x += (left ? -1 : 1) * (1f - grove) * 9f;
                t.h = (8f+rnd.nextFloat()*12f) * (.65f + .43f*grove);
                t.widthK=.20f+rnd.nextFloat()*.14f;
            }
            if (section==1 && t.s>27 && t.s<136) {
                t.x = (left?-1:1)*(34+rnd.nextFloat()*20);
            }
            if (Course.lodge(section,left?-1:1) && Math.abs(t.s - chaletS(left ? -1 : 1)) < 8f && Math.abs(t.x) < 30f) {
                t.x = left ? -32f : 32f;
            }
            if (section==2 && t.s>12 && t.s<149) {
                t.x = (left ? -1 : 1) * (i%5==0 ? 17.8f : 45f+rnd.nextFloat()*10);
            }
            if (section==Cableway.SECTION && Math.abs(t.s-Cableway.CROSSING)<9)
                t.s = Cableway.CROSSING - 10 - rnd.nextFloat()*12;
            if(section==Course.CAVE || section==Course.TUNNEL)
                t.s = i<6 ? 5+i*2 : 144+(i-6)*2;
            if(section==Course.VILLAGE) t.x+=Math.signum(t.x)*16;
            if (clearing(section, left ? -1 : 1, t.s) && Math.abs(t.x) < 29)
                t.x = left ? -32 : 32;
            t.baseY = terrainH(t.x, t.s) - .25f - (section==1 ? ravine(t.x,t.s) : 0);
            trees[i] = t;
        }
        return trees;
    }

    /** Gift boxes around the big tree in local tree space: {x, z, size, yaw}. */
    private static float[][] makeGiftBoxes() {
        Random rnd = new Random(5);
        float[][] gifts = new float[10][4];
        for (int i = 0; i < gifts.length; i++) {
            float a = (float) (i * Math.PI * 2 / 10 + rnd.nextFloat() * 0.35f);
            float r = 8.2f + rnd.nextFloat() * 2.2f;
            float s = 1.15f + rnd.nextFloat() * 0.8f;
            float yaw = rnd.nextFloat() * 360f;
            gifts[i][0] = r * (float) Math.sin(a);
            gifts[i][1] = r * (float) Math.cos(a);
            gifts[i][2] = s;
            gifts[i][3] = yaw;
        }
        return gifts;
    }

    private static final float[][] LIGHT_PALETTE = {
            {1.0f, 0.30f, 0.34f}, {1.0f, 0.80f, 0.24f}, {0.30f, 0.86f, 1.0f},
            {1.0f, 0.44f, 0.84f}, {0.48f, 0.95f, 0.46f}, {1.0f, 0.62f, 0.26f}
    };

    /** Garland beads wrapping the side-slope firs; positions in one section's world coordinates. */
    static float[][] buildSideLights(SideTree[] trees, int section) {
        int perTree = 12;
        int n = trees.length * perTree;
        float[] pos = new float[n * 3];
        float[] col = new float[n * 4];
        int k = 0;
        for (int i = 0; i < trees.length; i++) {
            SideTree t = trees[i];
            for (int j = 0; j < perTree; j++) {
                float u = j / (float) (perTree - 1);
                float y = t.baseY + t.h * (0.26f + 0.62f * u);
                float rr = t.h * t.radialScale() * (t.widthK < 0.266f ? 0.225f : 0.296f) * (0.76f - 0.62f * u);
                float a = u * 4.0f * (float) (Math.PI * 2) + i * 1.3f;
                pos[k * 3] = t.x + Course.line(section,t.s) + rr * (float) Math.cos(a);
                pos[k * 3 + 1] = y + Course.offset(section,t.x,t.s);
                pos[k * 3 + 2] = -t.s + rr * (float) Math.sin(a);
                float[] c = LIGHT_PALETTE[(k + i) % LIGHT_PALETTE.length];
                col[k * 4] = c[0]; col[k * 4 + 1] = c[1]; col[k * 4 + 2] = c[2];
                col[k * 4 + 3] = (k * 0.37f + i * 0.21f) % 1f;
                k++;
            }
        }
        return new float[][]{pos, col};
    }

    /** Follow each of the seven Blender boughs, with fewer lamps near the tip. */
    static float[][] buildLights() {
        int count = 0;
        for (int tier = 0; tier < 7; tier++) count += 45 - tier * 5;
        float[] pos = new float[count*3], col = new float[count*4];
        int k = 0;
        for (int tier = 0; tier < 7; tier++) {
            int lamps = 45 - tier * 5;
            float fraction = tier / 6f;
            float width = 5.84f * (1f - 0.768f * fraction);
            for (int j = 0; j < lamps; j++, k++) {
                double angle = 2 * Math.PI * j / lamps;
                float sag = (float) Math.cos(5 * angle);
                float r = width * (0.924f + 0.052f*sag);
                angle += 0.617 * tier;
                pos[3*k] = r * (float) Math.cos(angle);
                pos[3*k+1] = 13f * (0.128f + 0.621f*fraction
                        + (0.298f - 0.047f*fraction)*(0.207f - 0.068f*sag));
                pos[3*k+2] = r * (float) Math.sin(angle);
                float[] c = LIGHT_PALETTE[k % LIGHT_PALETTE.length];
                System.arraycopy(c, 0, col, 4*k, 3);
                col[4*k+3] = (k*0.37f) % 1;
            }
        }
        return new float[][]{pos,col};
    }
}
