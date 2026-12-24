package com.ungurenko.elkarunner;

import java.util.Arrays;
import java.util.HashSet;

public final class CourseCheck {
    private static void check(boolean ok,String message) {
        if(!ok) throw new AssertionError(message);
    }

    private static void geometry() {
        int max=0;
        for(int scene=0;scene<=9;scene++) {
            MeshBuilder mesh=WorldBuilder.buildSlope(.6f,.8f,1,scene,WorldBuilder.sideTrees(scene));
            max=Math.max(max,mesh.vertexCount());
            for(int i=0;i<mesh.indexCount();i++)
                check((mesh.idxArray()[i]&65535)<mesh.vertexCount(),"mesh index");
            for(int id=scene*3;id<Math.min(Course.COUNT,scene*3+3);id++) {
                MeshBuilder b=mesh.copy();
                Course.bend(b,id);
                for(int i=0;i<b.vertexCount()*3;i++)
                    check(Float.isFinite(b.posArray()[i]) && Float.isFinite(b.normArray()[i]),"mesh");
                for(int x=-14;x<=14;x++) for(int s=0;s<=160;s+=160) {
                    check(Course.line(id,s)==0 && Course.offset(id,x,s)==0,"seam");
                    float near=s==0?.01f:159.99f;
                    check(Math.abs(Course.offset(id,x,near))<.0001f && Math.abs(Course.line(id,near))<.0001f,"tangent");
                }
            }
        }
        System.out.println("Mesh maximum: "+max);
    }

    static int[] scenes=new int[10];
    static int jumps, gates, longGates, hard, injuries, flips, waveCount;
    static float shortMin=100,shortMax,longMin=100,longMax;
    static float minWarning=100, maxAir, maxSpeed;
    static HashSet<String> runs=new HashSet<>();

    private static void ride(int seed,int sections,float dt) {
        GameState st=new GameState(null,null);
        st.reset(seed);
        Course c=st.course;
        int previous=-1, branch=0;
        boolean wantHard=(seed&1)==1;
        float warn=-1, last=-1, air=0;
        StringBuilder ids=new StringBuilder();
        float lastCenter=0, lastRow=-100;
        float gateStart=0, gateEnd=-1;
        boolean large=false;
        while(st.distance<sections*160) {
            int k=Course.index(st.distance);
            if(k!=previous) {
                scenes[c.scene(k)]++;
                if(k>0) {
                    check(Math.abs(c.link(k-1).displacement(160)-c.link(k).displacement(0))<.001f,"bend seam");
                    float x0=c.x(160*k), before=c.x(160*k-.25f), after=c.x(160*k+.25f);
                    check(Math.abs(2*x0-before-after)<.03f,"turn seam");
                }
                if(k<12) ids.append((char)('A'+c.id(k)));
                previous=k;
                for(GameState.Obstacle o:st.obstacles) {
                    if(o.s<k*160 || o.s>=(k+1)*160 || o.s==lastRow || c.scene(k)==Course.FORK) continue;
                    for(GameState.Obstacle p:st.obstacles) if(o.s==p.s) {
                        check(Math.abs(p.x)<c.width(p.s),"obstacle outside");
                    }
                    // Search for a traversable strip near the previous exit.
                    float best=100;
                    for(float x=-6;x<=6;x+=.25f) {
                        boolean open=true;
                        for(GameState.Obstacle p:st.obstacles) if(o.s==p.s && Math.abs(p.x-x)<2.05f) open=false;
                        if(open && Math.abs(x-lastCenter)<Math.abs(best-lastCenter)) best=x;
                    }
                    check(best!=100 && Math.abs(best-lastCenter)<=9.5f*(o.s-lastRow)/32,"corridor");
                    lastCenter=best; lastRow=o.s; waveCount++;
                }
            }
            if(st.signSide!=0 && warn<0) warn=st.runTime;
            // Drive the real controls without changing the rider, collisions, or lives.
            float target=0;
            if(st.signSide!=0) target=st.signSide*(wantHard?8:-8);
            else if(c.scene(k)==Course.FORK && st.distance-k*160<120) target=c.link(k).choice*8;
            else {
                float row=st.distance+55;
                for(GameState.Obstacle o:st.obstacles)
                    if(!o.crossed && o.s<row) row=o.s;
                for(int i=0;i<32;i++) {
                    float test=(i%2==0?1:-1)*((i+1)/2)*.5f;
                    boolean safe=true;
                    for(GameState.Obstacle o:st.obstacles)
                        if(o.s==row && Math.abs(o.x-test)<1.9f) safe=false;
                    if(safe) { target=test; break; }
                }
            }
            float steer=Math.max(-1,Math.min(1,(target-st.x)*.66f-st.vx*.043f));
            boolean jump=st.distance>46 && !st.grounded && !st.trickActive;
            st.update(dt,steer,0,jump);
            if(st.gameOver) throw new AssertionError("Crash "+seed+" at "+st.distance);
            if(branch!=st.branchCount) {
                Course.Link f=c.link(Course.index(st.distance));
                check(warn>=0,"missing preview");
                minWarning=Math.min(minWarning,st.runTime-warn);
                check(st.runTime-warn>=4,"late sign");
                check((f.choice==f.riskSide)==wantHard,"fork choice seed="+seed+" k="+k+" x="+st.x+" risk="+f.riskSide+" choice="+f.choice+" time="+st.runTime+" sign="+st.signSide);
                gateStart=st.runTime;
                large=f.id==Course.LONG;
                gateEnd=k*160+(large?160*(f.length+1):112);
                if(f.id==Course.LONG) {
                    check(c.link(k+1).sweep*f.choice>0,"branch direction");
                    check(c.link(k+f.length+1).displacement(0)==0,"rejoin");
                    check(c.id(k+1)==(wantHard?f.hard:f.easy),"wrong route");
                    longGates++;
                }
                if(wantHard) hard++;
                branch++; gates++; warn=-1;
            }
            if(gateEnd>0 && st.distance>=gateEnd) {
                float duration=st.runTime-gateStart;
                if(large) {longMin=Math.min(duration,longMin); longMax=Math.max(duration,longMax);}
                else {shortMin=Math.min(duration,shortMin); shortMax=Math.max(duration,shortMax);}
                gateEnd=-1;
            }
            if(c.scene(k)==Course.FORK && st.distance-k*160>=58 && st.distance-k*160<=111)
                check(st.x*c.link(k).choice>=5,"divider");
            check(st.distance>last && Float.isFinite(st.y) && st.y>=0,"position");
            last=st.distance;
            check(st.speed>=12 && st.speed<=32,"speed");
            maxSpeed=Math.max(maxSpeed,st.speed);
            air=st.grounded?0:air+dt;
            maxAir=Math.max(maxAir,air);
            check(air<3,"air time");
            check(st.obstacles.size()<60 && st.starsList.size()<140 && st.ramps.size()<5,"storage");
        }
        injuries+=3-st.lives;
        runs.add(ids.toString());
        jumps+=st.naturalJumps;
        flips+=st.tricks;
        check(st.naturalJumps>0,"no natural jump seed "+seed);
    }

    public static void main(String[] args) {
        RideCheck.run();
        RenderCheck.run();
        geometry();
        GameState passive=new GameState(null,null);
        passive.reset(62);
        for(int i=0;i<3600 && passive.branchCount==0 && !passive.gameOver;i++)
            passive.update(1f/60,0,0,false);
        Course.Link first=passive.course.link(Course.index(passive.distance));
        check(passive.branchCount==1 && first.choice==-first.riskSide,"default route");
        passive.reset(62);
        check(passive.stars==0 && passive.tricks==0 && passive.branchCount==0 && passive.lives==3,"reset");
        for(int i=0;i<1000;i++) ride(i,18,1f/30);
        for(int i=0;i<4;i++) ride(i,150,1f/60);
        System.out.println("Unique prefixes "+runs.size()+" scenes "+Arrays.toString(scenes));
        System.out.println("Gates "+gates+" long "+longGates+" hard "+hard+" shortest warning "+minWarning);
        System.out.println("Hits "+injuries+" rows "+waveCount+" natural jumps "+jumps+" flips "+flips+" max air "+maxAir+" max speed "+maxSpeed);
        System.out.println("Durations short "+shortMin+".."+shortMax+" long "+longMin+".."+longMax);
        check(shortMin>=3 && shortMax<=7 && longMin>=15 && longMax<=30,"fork duration");
        check(injuries==0,"collision on test line");
        check(runs.size()>990 && hard>0 && longGates>0 && flips>0,"coverage");
        for(int n:scenes) check(n>0,"missing scene");
    }
}
