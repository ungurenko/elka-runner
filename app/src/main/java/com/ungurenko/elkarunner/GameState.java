package com.ungurenko.elkarunner;

import java.util.ArrayList;
import java.util.Random;

/**
 * Pure gameplay state for the open-slope runner: free lateral steering, ramps, tricks,
 * obstacles, stars, lives and score. Updated on the GL thread.
 */
final class GameState {
    static final int OB_SNOWMAN = 0, OB_GIFT_RED = 1, OB_GIFT_TEAL = 2, OB_ICE = 3;
    static final float OB_CLEAR_Y = 0.62f;
    static final float RAMP_W = CharacterBuilder.RAMP_W;
    static final float RAMP_LEN = CharacterBuilder.RAMP_LEN;
    static final float RAMP_H = CharacterBuilder.RAMP_H;

    interface Listener {
        void onHit();
        void onReward(boolean trick);
        void onGameOver();
    }

    static final class Obstacle {
        float x;
        float s;
        int type;
        float scale;
        float yaw;
        boolean crossed;
    }

    static final class Ramp {
        float x;
        float s;
        boolean used;
    }

    static final class StarItem {
        float x;
        float s;
        float y;
        float phase;
        boolean taken;
    }

    // Player state (read by renderer / HUD on other threads).
    volatile float x = 0f;
    volatile float y = 0f;
    volatile float vx = 0f;
    volatile float vy = 0f;
    volatile float speed = 13f;
    volatile float distance = WorldBuilder.START_S;
    volatile float trickAngle = 0f;
    volatile boolean trickActive = false;
    volatile boolean grounded = true;
    volatile int stars = 0;
    volatile int lives = 3;
    volatile int score = 0;
    volatile int tricks = 0;
    volatile float invuln = 0f;
    volatile float runTime = 0f;
    volatile boolean gameOver = false;

    final ArrayList<Obstacle> obstacles = new ArrayList<>();
    final ArrayList<Ramp> ramps = new ArrayList<>();
    final ArrayList<StarItem> starsList = new ArrayList<>();

    private float airTime = 0f;
    private Ramp currentRamp = null;

    float carve() {
        float curvature = (course.turn(distance+6)-course.turn(distance-6))/12f;
        return vx + Math.max(-4f,Math.min(4f,curvature*speed*speed*.38f));
    }

    float groundGrade() {
        return course.grade(x,distance) + (currentRamp == null ? 0 : CharacterBuilder.grade(distance - currentRamp.s)+WorldBuilder.SLOPE);
    }
    final Course course=new Course();
    private int nextSection;
    private float lastJump, freeX, lastWave, lastRamp;
    private float vertical, momentum;
    int naturalJumps, branchCount;
    volatile int signSide, signEasy, signHard, selectedSide;
    volatile float signProgress;
    volatile boolean signLarge;
    float impact, lean;
    private float landing;
    private float flipBuffer;
    private static final float TURN = (float) (2 * Math.PI);
    private static final float SPIN = 13f;
    private boolean fullTurn;

    // Check clearance once per revolution. A late press tucks without
    // starting another upside-down pose just before contact.
    private boolean hasRoomToSpin() {
        float t = TURN / SPIN;
        float futureFloor = course.floor(x + vx * t, distance + speed * t);
        return y + course.floor(x, distance) + (vertical - 10.75f * t) * t >= futureFloor;
    }

    float visualSpin() {
        if (!trickActive || !fullTurn) return 0;
        float u = (trickAngle % TURN) / TURN;
        return TURN * u * u * (3 - 2 * u);
    }


    float compression() {
        float t = 1 - landing;
        return impact * (float) Math.sin(Math.PI * t) * (1 - t);
    }
    private float steeringIntent;

    private final Random rnd = new Random();
    private final Sfx sfx;
    private final Listener listener;

    GameState(Sfx sfx, Listener listener) {
        this.sfx = sfx;
        this.listener = listener;
    }

    static float wrapPi(float a) {
        while (a > (float) Math.PI) a -= (float) (Math.PI * 2);
        while (a < -(float) Math.PI) a += (float) (Math.PI * 2);
        return a;
    }

    static float wrap2pi(float a) {
        while (a >= (float) (Math.PI * 2)) a -= (float) (Math.PI * 2);
        while (a < 0) a += (float) (Math.PI * 2);
        return a;
    }

    void reset() { reset(System.nanoTime()); }

    void reset(long seed) {
        x = 0f;
        y = 0f;
        vx = 0f;
        vy = 0f;
        grounded = true;
        trickActive = false;
        trickAngle = 0f;
        airTime = 0f;
        distance = WorldBuilder.START_S;
        speed = 13f;
        stars = 0;
        lives = 3;
        tricks = 0;
        score = 0;
        invuln = 0f;
        runTime = 0f;
        gameOver = false;
        obstacles.clear();
        ramps.clear();
        starsList.clear();
        currentRamp = null;
        nextSection=naturalJumps=branchCount=signSide=0;
        lastJump=lastWave=lastRamp=-100;
        momentum=13;
        vertical=freeX=steeringIntent=landing=impact=lean=flipBuffer=0;
        course.reset(seed);
        rnd.setSeed(seed ^ 0x5EED1234L);
        populate(0);
        nextSection=1;
    }

    private int chosenSide(Course.Link f) {
        return x*f.riskSide>1 && steeringIntent!=0 ? f.riskSide : -f.riskSide;
    }

    private void fork(float steer) {
        int k=Course.index(distance);
        Course.Link f=course.link(k);
        if(f.id<Course.SHORT) {
            k++;
            f=course.link(k);
        }
        float at=distance-k*Course.LENGTH;
        if(f.id<Course.SHORT || at < -135 || at > 148) {
            signSide=0;
            steeringIntent=0;
            return;
        }
        if(at<Course.DECISION) {
            if(Math.abs(steer)>.05f) steeringIntent=1;
            // Gently return an unattended rider to the centre before the splitter.
            if(steeringIntent==0 && at<-10) {
                float extent=Math.max(0,14.4f-(at+135)*.14f);
                x=Math.max(-extent,Math.min(extent,x));
            }
            signProgress=(at+135)/155;
            signLarge=f.id==Course.LONG;
            signEasy=f.easy/3;
            signHard=f.hard/3;
            selectedSide=chosenSide(f);
            signSide=f.riskSide;
            return;
        }
        signSide=0;
        if(f.choice==0) {
            int side=chosenSide(f);
            course.choose(k,side);
            branchCount++;
            // Pull smoothly into the selected lane before the first rock.
            entryX=x;
            steeringIntent=0;
        }
        float end=f.id==Course.SHORT?112:142;
        if(at<end) {
            float u=Math.min(1,(at-Course.DECISION)/37f);
            float bound=f.choice==f.riskSide ? 5.2f : 7.65f;
            float edge=entryX*f.choice+(bound-entryX*f.choice)*u*u*(3-2*u);
            if(x*f.choice<edge) {
                x=edge*f.choice;
                if(vx*f.choice<0) vx=0;
            }
        }
    }
    private float entryX;

    void update(float dt, float steer, float impulse, boolean jumpInput) {
        // Consume edges once, even when a slow TV needs several physics steps.
        int steps = Math.max(1, (int) Math.ceil(dt * 120f - .0001f));
        for (int i = 0; i < steps && !gameOver; i++) {
            step(dt / steps, steer, i == 0 ? impulse : 0, i == 0 && jumpInput);
        }
    }

    private void step(float dt, float steer, float impulse, boolean jumpInput) {
        runTime += dt;
        invuln = Math.max(0f, invuln - dt);
        landing = Math.max(0, landing - dt / .30f);
        float previousX = x;
        boolean ice = course.scene(Course.index(distance)) == Course.LAKE;
        if (impulse != 0) {
            // A tap initiates an edge change. Repeated taps cannot stack boosts.
            float along = vx * impulse;
            vx = impulse * (along < 0 ? along * .25f + 3.8f : Math.max(along, 3.8f));
        }
        float oldVx = vx;
        if (steer != 0) {
            float target = 9.5f * steer;
            float rate = (ice ? 19f : 34f) * (vx * steer < 0 ? 2f : 1f);
            vx += Math.max(-rate * dt, Math.min(rate * dt, target - vx));
        } else {
            vx *= (float) Math.exp(-dt * (ice ? 3.2f : 7f));
            if (Math.abs(vx) < .02f) vx = 0;
        }
        x += (oldVx + vx) * .5f * dt;
        float maxX = course.width(distance);
        if (x > maxX) {
            x = maxX;
            vx = 0f;
        } else if (x < -maxX) {
            x = -maxX;
            vx = 0f;
        }

        // A bounded cruise speed plus gravity. Retain momentum through bowls and up hills.
        float oldS=distance;
        int section=Course.index(oldS);
        float cruise=14f+Math.min(13f,runTime*.145f);
        float grade=course.grade(x,distance);
        if(course.scene(section)==Course.TUNNEL) cruise+=3;
        float accel=(cruise-speed)*.83f-(grade+WorldBuilder.SLOPE)*27;
        speed=Math.max(12f,Math.min(32f,speed+dt*Math.max(-9,Math.min(9,accel))));
        momentum=Math.max(speed,momentum-1.6f*dt);
        distance+=speed*dt;
        if(Course.index(distance)!=section) course.prepare(section+1);
        fork(steer!=0?steer:impulse);
        score=currentScore();
        float intent = steer != 0 ? steer : impulse;
        float edge = carve() + (intent == 0 ? 0 : (9.5f * intent - vx) * .32f);
        lean += (edge - lean) * (1f - (float) Math.exp(-dt * 22f));

        // A second press just after takeoff must survive the initial tuck.
        if (jumpInput && !grounded && !trickActive) flipBuffer = .09f;
        // Ramp riding and launch.
        if (grounded) {
            Ramp on = null;
            for (int i = 0; i < ramps.size(); i++) {
                Ramp r = ramps.get(i);
                if (distance >= r.s - RAMP_LEN * 0.5f
                        && distance <= r.s + RAMP_LEN * 0.5f
                        && Math.abs(x - r.x) <= RAMP_W * 0.5f - 0.2f) {
                    on = r;
                    break;
                }
            }
            if (on != null) {
                y = CharacterBuilder.lift(distance - on.s);
                currentRamp = on;
            }
            // Launch as soon as the front edge is passed while still aligned.
            if (currentRamp != null
                    && distance > currentRamp.s + RAMP_LEN * 0.5f
                    && Math.abs(x - currentRamp.x) <= RAMP_W * 0.5f + 0.25f
                    && !currentRamp.used) {
                grounded = false;
                vy = 9.5f + speed * 0.10f;
                vertical=vy+speed*grade;
                lastJump=distance;
                y = RAMP_H;
                airTime = 0f;
                currentRamp.used = true;
                currentRamp = null;
                if (sfx != null) sfx.jump();
            }
            // Dropped off the side, or past the edge without launching.
            if (grounded && currentRamp != null) {
                boolean onRamp = distance >= currentRamp.s - RAMP_LEN * 0.5f
                        && distance <= currentRamp.s + RAMP_LEN * 0.5f
                        && Math.abs(x - currentRamp.x) <= RAMP_W * 0.5f - 0.2f;
                if (!onRamp) {
                    currentRamp = null;
                    y = 0f;
                }
            }
            if (grounded && currentRamp == null) y = 0f;
        }

        // Regular jump from the snow.
        if (jumpInput && grounded) {
            vy = 7.4f;
            vertical=vy+speed*grade;
            lastJump=distance;
            grounded = false;
            airTime = 0f;
            currentRamp = null;
            if (sfx != null) sfx.jump();
        }

        // A convex lip releases the board. The uphill tangent carries into the flight.
        if(grounded && currentRamp==null && distance-lastJump>35 && momentum>=13
                && course.scene(section)!=Course.FORK && crest(oldS,distance)) {
            vy=3.6f+momentum*.11f;
            vertical=grade*speed+vy;
            lastJump=distance;
            naturalJumps++;
            grounded=false;
            airTime=0;
            if(sfx!=null) sfx.jump();
        }

        // Flight and landing.
        if (!grounded) {
            airTime += dt;
            if (trickActive && fullTurn) {
                int previous = (int) (trickAngle / TURN);
                trickAngle += dt * SPIN;
                if ((int) (trickAngle / TURN) > previous) fullTurn = hasRoomToSpin();
            }
            // Preserve vertical momentum when the terrain curves underneath the board.
            float before=y;
            y+=(vertical-10.75f*dt)*dt+course.floor(previousX,oldS)-course.floor(x,distance);
            vertical-=21.5f*dt;
            vy=dt>0 ? (y-before)/dt : vy;
            if (y <= 0f && vy <= 0f) {
                impact = Math.min(1, -vy / 12f);
                landing = 1;
                flipBuffer = 0;
                if (sfx != null) sfx.land(impact);
                y = 0f;
                vy = 0f;
                grounded = true;
                if (trickActive) {
                    int flips = (int) (trickAngle / TURN);
                    if (flips > 0) {
                        tricks += flips;
                        score = currentScore();
                        if (sfx != null) sfx.star();
                        if (listener != null) listener.onReward(true);
                    }
                    trickActive = false;
                    trickAngle = 0f;
                }
            }
        }

        // Start a flip in the air (not on the jump frame).
        if (flipBuffer > 0 && !grounded && !trickActive && airTime >= .05f) {
            flipBuffer = 0;
            trickActive = true;
            fullTurn = hasRoomToSpin();
            trickAngle = 0f;
            if (sfx != null) sfx.flip();
        }
        flipBuffer = Math.max(0, flipBuffer - dt);

        // Obstacles: crossing and hit check.
        for (int i = obstacles.size() - 1; i >= 0; i--) {
            Obstacle ob = obstacles.get(i);
            if (!ob.crossed && distance >= ob.s) {
                ob.crossed = true;
                if (Math.abs(x - ob.x) < 1.15f && y < OB_CLEAR_Y && invuln <= 0f) hit();
            }
            if (ob.s < distance - 15f || (ob.crossed && ob.s < distance - 10f)) {
                obstacles.remove(i);
            }
        }

        // Stars: pickup check.
        for (int i = starsList.size() - 1; i >= 0; i--) {
            StarItem s = starsList.get(i);
            if (!s.taken && Math.abs(distance - s.s) < 1.9f
                    && Math.abs(x - s.x) < 1.45f
                    && Math.abs(y - s.y) < 1.9f) {
                s.taken = true;
                stars++;
                score = currentScore();
                if (sfx != null) sfx.star();
                if (listener != null) listener.onReward(false);
            }
            // Retire missed stars at the end of the pickup window, before they cross the camera.
            if (s.taken || s.s < distance - 1.9f) starsList.remove(i);
        }

        // Spawn ahead and clean up old ramps.
        while(nextSection*Course.LENGTH<distance+172) {
            Course.Link prev=course.link(nextSection-1);
            if(prev.id==Course.LONG && prev.choice==0) break;
            populate(nextSection++);
        }
        for (int i = ramps.size() - 1; i >= 0; i--) {
            if (ramps.get(i).s < distance - 20f) ramps.remove(i);
        }
    }

    private int currentScore() {
        return (int) Math.max(0f, distance - WorldBuilder.START_S) + stars * 10 + tricks * 50;
    }

    private void hit() {
        lives--;
        invuln = 1.8f;
        if (sfx != null) sfx.hit();
        if (listener != null) listener.onHit();
        if (lives <= 0) {
            lives = 0;
            gameOver = true;
            if (listener != null) listener.onGameOver();
        }
    }

    private boolean crest(float from,float to) {
        return course.grade(0,from)>0 && course.grade(0,to)<=0
                && course.grade(0,to+9)<-.09f;
    }

    private void star(float sx,float s,float height) {
        StarItem item=new StarItem();
        item.x=sx;
        item.s=s;
        item.y=height;
        item.phase=1.2f*s;
        starsList.add(item);
    }

    private void ramp(float rx,float s,float pace) {
        Ramp r=new Ramp();
        r.x=rx;
        r.s=lastRamp=s;
        ramps.add(r);
        float lip=s+RAMP_LEN*.5f;
        float vertical=9.5f+.1f*pace+pace*course.grade(rx,lip);
        for(int i=1;i<=5;i++) {
            float t=i*.17f;
            float ds=pace*t;
            float h=RAMP_H+t*(vertical-10.75f*t)+course.floor(rx,lip)-course.floor(rx,lip+ds);
            star(rx,lip+ds,Math.max(1,h+.7f));
        }
    }

    // Leave room for the longest landing, including crests in the preceding section.
    private boolean clear(float s,float behind,float ahead) {
        if(s>=lastRamp-behind && s<=lastRamp+ahead) return false;
        for(int i=-(int)behind;i<=ahead;i+=2) {
            if(crest(s+i,s+i+2)) return false;
        }
        return true;
    }

    private void populate(int k) {
        float start=k*Course.LENGTH;
        Course.Link l=course.link(k);
        float pace=Math.min(28,14+start*.007f);
        if(l.id>=Course.SHORT) {
            for(int i=0;i<5;i++) star(-8*l.riskSide,start+57+i*9,1.1f);
            for(int i=0;i<10;i++) star(8*l.riskSide,start+48+i*3.2f,1.1f);
            ramp(8*l.riskSide,start+85,pace);
            obstacle(12.1f*l.riskSide,start+73);
            obstacle(5.3f*l.riskSide,start+73);
            freeX=0;
            lastWave=start+73;
            return;
        }
        boolean approach=course.id(k+1)>=Course.SHORT;
        boolean afterGate=k>0 && course.id(k-1)>=Course.SHORT;
        float rx=(rnd.nextFloat()-.5f)*14;
        if(k==0) ramp(0,42,15);
        else if(!approach && k%2!=0 && clear(start+55,45,46))
            ramp(rx,start+55,pace);
        // A bounded moving gap: even on ice the next centre is reachable.
        float spacing=k<3 ? 44 : l.premium ? 31 : k<18 ? 39 : 35;
        for(float s=start+(afterGate?54:24);s<start+(approach?30:148);s+=spacing) {
            if(k==0 && s<100 || s-lastWave<spacing || !clear(s,61,19)
                    || s<lastRamp+65 || !visible(s)) continue;
            float reach=k<4?1.7f:6;
            freeX=Math.max(-reach,Math.min(reach,freeX+7*rnd.nextFloat()-3.5f));
            float edge=course.width(s)-1;
            float gap=l.premium?2.75f:3.25f;
            float left=freeX-gap, right=freeX+gap;
            if(left>=-edge) obstacle(left,s);
            if(right<=edge) obstacle(right,s);
            if(k>2 && (l.premium || rnd.nextBoolean()))
                obstacle(freeX>0 ? -edge : edge,s);
            lastWave=s;
        }
        for(int line=0;line<(l.premium?4:3);line++) {
            float sx=k==0 && line==0?0:(rnd.nextFloat()-.5f)*15;
            float first=start+22+line*(l.premium?35:48);
            int count=l.premium?7:5;
            for(int i=0;i<count;i++) {
                float s=first+i*3;
                if(Math.abs(s-lastRamp)<5 || (s>lastRamp && s-lastRamp<37)) continue;
                boolean blocked=false;
                for(Obstacle ob:obstacles) if(Math.abs(ob.s-s)<3 && Math.abs(ob.x-sx)<2) blocked=true;
                if(!blocked) star(sx,s,1.1f);
            }
        }
    }

    private boolean visible(float s) {
        // Check a conservative sight line from the chase camera, not just row spacing.
        for(int side=-1;side<=1;side++) {
            float x=side*8f;
            float from=s-50, eye=course.floor(x,from)+3.1f;
            float top=course.floor(x,s)+.85f;
            for(int d=4;d<50;d+=3)
                if(course.floor(x,from+d)>eye+(top-eye)*d/50f) return false;
        }
        return true;
    }

    private void obstacle(float ox,float s) {
        Obstacle ob=new Obstacle();
        ob.x=ox;
        ob.s=s;
        ob.type=rnd.nextInt(4);
        ob.scale=.92f+rnd.nextFloat()*.16f;
        ob.yaw=rnd.nextFloat()*360;
        obstacles.add(ob);
    }
}
