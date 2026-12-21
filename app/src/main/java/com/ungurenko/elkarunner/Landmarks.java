package com.ungurenko.elkarunner;

import java.util.Random;

/** Landmarks are built in local slope space, then deformed along with the piste. */
final class Landmarks {
    private Landmarks() {}

    static void add(MeshBuilder b, int scene) {
        Random r=new Random(412+scene);
        switch(scene) {
            case Course.CAVE, Course.TUNNEL -> gallery(b,scene==Course.CAVE,r);
            case Course.VILLAGE -> village(b);
            case Course.RIDGE -> clouds(b,r);
            case Course.FORK -> divider(b,r);
        }
    }

    private static void gallery(MeshBuilder b, boolean ice, Random r) {
        // A continuous faceted vault. End rings flare towards daylight.
        int facets=16;
        b.gloss(ice?.64f:.21f);
        for(int i=0;i<=30;i++) {
            float s=20+i*4, flare=Math.max(0,4-Math.min(i,30-i));
            for(int j=0;j<=facets;j++) {
                double a=Math.PI*j/facets;
                float cs=(float)Math.cos(a), sn=(float)Math.sin(a);
                float radius=17+flare+(ice?2*r.nextFloat():0);
                float light=ice?.36f+.25f*r.nextFloat():.76f+.17f*sn;
                float y=-WorldBuilder.SLOPE*s-3+sn*(18+flare+(ice?3*r.nextFloat():0));
                int p=b.vertex(radius*cs,y,-s,-cs,-sn,0,
                        ice?.27f*light:light*.79f,light,ice?.94f:1,1);
                if(i>0 && j>0) b.quad(p-facets-2,p-facets-1,p,p-1);
            }
        }
        for(int side=-1;side<=1;side+=2) {
            for(int i=0;i<12;i++) {
                float s=23+10*i, y=-WorldBuilder.SLOPE*s;
                if(ice) {
                    for(int j=0;j<4;j++) {
                        float x=side*(13.9f+r.nextFloat()*2.2f), t=s+2*j;
                        b.gloss(.83f);
                        b.cylinder(x,y-3,-t,1+r.nextFloat(),.45f,5+5*r.nextFloat(),6,
                                .12f,.48f+r.nextFloat()*.37f,1);
                        b.octahedron(x,y+3,-t,1.1f,4.2f,1.1f,
                                new float[]{.12f,.4f,.83f},new float[]{.42f,1.5f,1.65f});
                        b.cylinder(side*(6+r.nextFloat()*6),y+9+r.nextFloat()*2,-t,
                                .02f,.9f,5,6,.45f,.89f,1);
                    }
                } else {
                    b.gloss(.12f);
                    for(int j=0;j<8;j++) {
                        double a=j*Math.PI/16, c=(j+1)*Math.PI/16;
                        b.beam(side*15.35f*(float)Math.cos(a),y-1+14.2f*(float)Math.sin(a),-s,
                                side*15.35f*(float)Math.cos(c),y-1+14.2f*(float)Math.sin(c),-s,
                                .58f,.64f,.31f,.16f,.12f);
                    }
                }
                b.gloss(1);
                b.box(side*13.9f,y+4.4f,-s,1.15f,.4f,1.3f,
                        ice?.22f:2.5f,ice?1.9f:1.55f,ice?2.3f:.36f);
            }
        }
    }

    private static void village(MeshBuilder b) {
        for(int i=0;i<6;i++) {
            float s=18+24*i, y=-WorldBuilder.SLOPE*s;
            for(int side=-1;side<=1;side+=2) {
                b.gloss(.15f);
                b.cylinder(side*15,y-.4f,-s,.18f,.12f,6,8,.14f,.09f,.15f);
                b.box(side*15,y+5.9f,-s,.94f,1.1f,.94f,2.6f,1.45f,.22f);
                b.cylinder(side*15,y+6.46f,-s,.93f,.05f,.68f,6,.15f,.13f,.19f);
            }
            if(i%2==0) continue;
            for(int j=-15;j<=15;j++) {
                float h=y+11+j*j*.012f;
                b.beam(j,h,-s,j+1,y+11+(j+1)*(j+1)*.012f,-s,.05f,.06f,.12f,.08f,.1f);
                b.sphere(j,h-.16f,-s,.21f,.27f,.21f,6,4,
                        j%3==0?.23f:2.8f,j%3==1?.17f:1.65f,j%3==0?2.4f:.16f);
            }
            for(int side=-1;side<=1;side+=2)
                b.cylinder(side*15.6f,y-1,-s,.23f,.13f,15,8,.29f,.16f,.11f);
        }
    }

    private static void clouds(MeshBuilder b,Random r) {
        for(int side=-1;side<=1;side+=2) {
            b.gloss(.12f);
            for(int i=0;i<48;i++) {
                float s=32+r.nextFloat()*96;
                b.sphere(side*(27+47*r.nextFloat()),-WorldBuilder.SLOPE*s-13-r.nextFloat()*6,-s,
                        11+r.nextFloat()*14,5+r.nextFloat()*6,9+r.nextFloat()*9,
                        9,5,.82f,.83f,.99f);
            }
            for(int i=0;i<12;i++) {
                float s=26+i*10, y=-WorldBuilder.SLOPE*s;
                b.cylinder(side*11.7f,y-.5f,-s,.09f,.07f,2.8f,7,.21f,.12f,.09f);
                b.box(side*11.25f,y+1.93f,-s,.94f,.57f,.06f,1,.19f,.04f);
            }
        }
    }

    private static void divider(MeshBuilder b,Random r) {
        for(int i=0;i<10;i++) {
            float s=62+i*5, y=-WorldBuilder.SLOPE*s;
            float h=3+6*(float)Math.sin(i*Math.PI/9)+r.nextFloat();
            b.gloss(.1f);
            b.cylinder(0,y-1,-s,3.8f,2.1f,h,7,.26f,.26f,.39f);
            b.sphere(0,y+h-1,-s,2.55f,1,3.4f,8,4,.9f,.95f,1);
        }
    }

    static MeshBuilder marker(boolean hard,int side) {
        MeshBuilder b=new MeshBuilder();
        b.box(0,1.4f,0,.24f,3.8f,.28f,.22f,.13f,.08f);
        b.box(0,3.8f,0,4.3f,2.1f,.26f,1,1,1);
        b.box(0,3.8f,.15f,4.08f,1.9f,.1f,hard?.98f:.02f,hard?.07f:.53f,hard?.07f:.26f);
        for(int d=-1;d<=1;d+=2)
            b.beam(.85f*side,3.8f,.25f,-.1f*side,3.8f+.64f*d,.25f,.31f,.12f,1.6f,1.6f,1.6f);
        return b;
    }
}
