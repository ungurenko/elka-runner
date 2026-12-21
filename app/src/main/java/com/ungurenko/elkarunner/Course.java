package com.ungurenko.elkarunner;

import java.util.Random;

/** A run owns a small window of links into a reusable library of terrain meshes.
 * Every link has the same end position and tangent, including the two exits of a fork. */
final class Course {
    static final int FOREST=0, BRIDGE=1, GORGE=2, LIFT=3, CAVE=4, VILLAGE=5,
            LAKE=6, TUNNEL=7, RIDGE=8, FORK=9;
    static final int SHORT=27, LONG=28, COUNT=29;
    static final int LENGTH=160, DECISION=20;
    static final String[] NAMES={"Лес", "Мост", "Ущелье", "Канатная дорога", "Ледяная пещера",
            "Деревушка", "Озеро", "Тоннель", "Хребет", "Развилка"};

    // Control points at 20 m intervals. Y is relative to the overall downhill grade.
    private static final int[][] LINES={
        {0,2,7,10,6,-1,-5,-3,0}, {0,-4,-9,-5,4,10,6,2,0},
        {0,3,11,14,9,0,-8,-6,0}, {0,-2,-7,-13,-15,-10,-4,-1,0},
        {0,6,9,2,-7,-9,-2,4,0}, {0,1,3,4,3,0,-2,-1,0},
        {0,-4,-6,1,9,6,-3,-5,0}, {0,3,9,15,16,12,5,1,0},
        {0,0,0,0,0,0,0,0,0}
    };
    private static final int[][] HILLS={
        {0,0,0,-3,-5,1,3,0,0}, {0,-2,-6,-5,2,5,-1,-2,0},
        {0,1,4,5,-2,-7,-6,-2,0}, {0,0,-1,-2,-1,0,2,1,0},
        {0,-3,-7,-2,4,-2,-5,0,0}, {0,1,-3,2,-3,2,-3,1,0},
        {0,-2,-4,1,4,5,-1,-3,0}, {0,1,0,-5,0,5,-2,-2,0},
        {0,0,-1,0,1,0,-1,0,0}, {0,1,4,0,-5,0,4,1,0},
        {0,1,3,1,-3,-5,-3,-1,0}, {0,0,-1,-3,-4,-3,-1,0,0}
    };
    // line, hill, lateral amplitude %, relief %, banking %. Three rides per setting.
    private static final int[][] SHAPES={
        {0,0,77,100,3},{1,1,110,94,8},{4,5,103,88,10},
        {5,3,60,55,0},{3,10,51,63,0},{7,11,45,100,0},
        {6,3,92,90,9},{4,4,107,94,13},{1,7,118,92,11},
        {3,0,72,97,5},{2,2,91,105,7},{0,6,124,96,10},
        {1,8,90,75,5},{6,5,88,54,10},{4,10,100,84,9},
        {0,3,100,90,4},{3,0,90,80,5},{6,6,94,72,7},
        {5,8,70,25,0},{3,11,74,40,0},{7,8,60,35,0},
        {5,10,105,82,3},{7,3,62,69,4},{1,2,74,70,6},
        {7,1,83,86,6},{2,4,90,100,10},{3,9,95,98,8},
        {8,8,0,0,0},{8,10,0,65,0}
    };

    static final class Link {
        int id, easy, hard, easyNext, hardNext, riskSide, choice, length;
        boolean premium;
        // Local distance from branch start, inverse span, signed lateral excursion.
        float along, inverse, sweep;
        float displacement(float s) {
            float t=Math.max(0,Math.min(1,(along+s)*inverse));
            float a=4*t*(1-t);
            return sweep*a*a;
        }
    }
    private final Link[] links = new Link[16];
    private final Random rng = new Random();
    private long runSeed;
    private int tail, nextFork, lastHard, lastSetting;
    private boolean large;
    Course() {
        for(int i=0;i<links.length;i++) links[i]=new Link();
        reset(0);
    }
    void reset(long seed) {
        runSeed=seed;
        rng.setSeed(seed);
        tail=-1;
        lastSetting=-1;
        lastHard=-5;
        nextFork=3+rng.nextInt(2);
        large=false;
        prepare(0);
    }
    Link link(int k) { return links[k & 15]; }
    int id(int k) { return k<0 ? 9 : link(k).id; }
    int scene(int k) { return id(k)/3; }
    static int index(float s) { return (int)Math.floor(s/LENGTH); }

    void prepare(int k) {
        while(tail < k+5) {
            int n=++tail;
            Link l=link(n);
            l.choice=0;
            l.premium=false;
            l.length=0;
            l.along=0;
            l.inverse=1f/LENGTH;
            long mix=(runSeed+n*0x9E3779B97F4A7C15L)*0xBF58476D1CE4E5B9L;
            l.sweep=(int)(mix>>>60)*.6f-4.5f;
            if(n==nextFork) {
                l.sweep=0;
                l.id=large ? LONG : SHORT;
                l.riskSide=rng.nextBoolean()?1:-1;
                l.length=large ? (n>=25 && rng.nextBoolean()?3:2) : 0;
                l.easy=(rng.nextBoolean()?VILLAGE:LAKE)*3;
                l.hard=(rng.nextBoolean()?CAVE:GORGE)*3+1+rng.nextInt(2);
                l.easyNext=(rng.nextBoolean()?BRIDGE:FOREST)*3;
                l.hardNext=(rng.nextBoolean()?RIDGE:TUNNEL)*3+1+rng.nextInt(2);
                nextFork=n+l.length+4+rng.nextInt(2);
                large=!large;
                lastSetting=FORK;
                continue;
            }
            int scene;
            if(n==0) scene=FOREST;
            else {
                do { scene=rng.nextInt(9); }
                while(scene==lastSetting || (n<3 && (scene==CAVE || scene==RIDGE))
                        || (n>1 && scene==scene(n-2)));
            }
            int variant=(n<2 || n-lastHard<=1 || n==nextFork-1)?0:rng.nextInt(3);
            if(variant>0) lastHard=n;
            l.id=scene*3+variant;
            lastSetting=scene;
        }
    }

    void choose(int k, int side) {
        Link f=link(k);
        if(f.choice!=0 || f.id<SHORT) return;
        f.choice=side;
        boolean hard=side==f.riskSide;
        for(int i=1;i<=f.length;i++) {
            Link l=link(k+i);
            l.premium=hard;
            l.along=(i-1)*LENGTH;
            l.inverse=1f/(f.length*LENGTH);
            l.sweep=side*29;
            l.id=i==1 ? (hard?f.hard:f.easy) : i==2 ? (hard?f.hardNext:f.easyNext)
                    : (hard?GORGE*3+2:LIFT*3);
        }
        // Both outcomes rejoin the same gentle section. Exclude either final approach.
        if(f.length>0) {
            Link exit=link(k+f.length+1);
            int next=scene(k+f.length+2);
            int meet=f.length==3 ? VILLAGE : LIFT;
            if(meet==next) meet=LAKE;
            exit.id=3*meet;
        }
    }

    static boolean lodge(int scene, int side) {
        return (scene==FOREST && side<0) || (scene==LIFT && side>0);
    }
    private static float spline(int[] p, float s) {
        if(s<=0 || s>=LENGTH) return 0;
        float u=s*.05f;
        int i=Math.min(7,(int)u);
        float t=u-i, a=p[i], b=p[i+1];
        float m=i==0?0:(b-p[i-1])*.5f, n=i==7?0:(p[i+2]-a)*.5f;
        return a+t*(m+t*(3*(b-a)-2*m-n+t*(2*(a-b)+m+n)));
    }
    static float line(int id,float s) {
        int[] p=SHAPES[id];
        return spline(LINES[p[0]],s)*p[2]*.01f;
    }
    static float bankAt(int id,float s) {
        if(s<=0 || s>=LENGTH) return 0;
        float curvature=(2*line(id,s)-line(id,s-15)-line(id,s+15))*.16f;
        return Math.max(-1,Math.min(1,curvature))*SHAPES[id][4]*.01f*blend(s);
    }
    static float blend(float s) {
        float t=Math.max(0,Math.min(1,Math.min(s,LENGTH-s)/22));
        return t*t*(3-2*t);
    }
    static float offset(int id,float x,float s) {
        int[] p=SHAPES[id];
        return spline(HILLS[p[1]],s)*p[3]*.01f+Math.max(-16,Math.min(16,x))*bankAt(id,s);
    }
    float x(float s) {
        int k=index(s);
        float local=s-k*LENGTH;
        return line(id(k),local)+(k<0?0:link(k).displacement(local));
    }
    float lift(float s) { return lift(0,s); }
    float lift(float x,float s) {
        int k=index(s);
        return offset(id(k),x,s-k*LENGTH);
    }
    float floor(float x,float s) { return WorldBuilder.terrainH(x,s)+lift(x,s); }
    float bank(float s) {
        int k=index(s);
        return bankAt(id(k),s-k*LENGTH);
    }
    float turn(float s) { return (x(s+1)-x(s-1))*.5f; }
    float rise(float s) { return (lift(s+1)-lift(s-1))*.5f; }
    float grade(float x,float s) { return (floor(x,s+1)-floor(x,s-1))*.5f; }
    float width(float s) {
        int k=index(s);
        float narrow=switch(scene(k)) {
            case RIDGE -> 4.8f;
            case TUNNEL,CAVE -> 3.2f;
            case GORGE -> 2.4f;
            default -> 0;
        };
        return 14.4f-narrow*blend(s-k*LENGTH);
    }

    static void bend(MeshBuilder b, int id) {
        float[] pos=b.posArray(), norm=b.normArray(), color=b.colArray();
        for (int i=0;i<b.vertexCount();i++) {
            int v=3*i;
            float s=-pos[v+2], x=pos[v];
            if (color[4*i+3]<0) color[4*i+3]=-64-x;
            pos[v]+=line(id,s);
            pos[v+1]+=offset(id,x,s);
            norm[v]-=bankAt(id,s)*norm[v+1];
            norm[v+2]+=.5f*((line(id,s+1)-line(id,s-1))*norm[v]
                    +(offset(id,x,s+1)-offset(id,x,s-1))*norm[v+1]);
        }
    }
}
