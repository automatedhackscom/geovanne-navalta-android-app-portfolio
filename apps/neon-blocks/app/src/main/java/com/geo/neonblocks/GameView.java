package com.geo.neonblocks;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.HapticFeedbackConstants;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Random;

/** Single Canvas renderer with a fixed logical coordinate space and responsive scaling. */
public final class GameView extends View {
    private static final float DW=400,DH=800,BX=85,BY=170,CELL=23;
    private static final int WHITE=0xffedf4ff,MUTED=0xff879bbd,CYAN=0xff55e8ff;
    private static final int[] COLORS={0xff43dbff,0xff527cff,0xffffa14b,0xffffdc55,0xff52edaa,0xffc283ff,0xffff6689};
    private static final int LEFT=1,RIGHT=2,DOWN=3,ROTATE=4,DROP=5,HOLD=6,PAUSE=7,SOUND=8,START=9,RESTART=10,CCW=11;
    private final Engine e=new Engine();
    private final Paint p=new Paint(3); private final RectF rr=new RectF(); private final Path path=new Path();
    private final Typeface normal=Typeface.create("sans-serif",Typeface.NORMAL),bold=Typeface.create("sans-serif-medium",Typeface.BOLD);
    private final Random rand=new Random(); private final ArrayList<Particle> particles=new ArrayList<>();
    private final SharedPreferences prefs; private final Sounds sounds;
    private final float[] pulse=new float[12]; private final RectF[] buttons=new RectF[12];
    private boolean muted,haptic=true,paused=true,started=false,alive=true,foreground=true;
    private int best,pressed,activePointer=-1; private boolean gesture,gestureMoved;
    private long lastFrame,gravity,groundedAt=-1,clearUntil,repeatAt,noticeUntil,shakeUntil;
    private float scale=1,ox,oy,downX,downY,anchorX,anchorY,drawX,drawY;
    private int clearCount,previousLevel=1; private int lockResets; private Engine.Lock clearing; private String notice="";
    private final Runnable loop=new Runnable(){public void run(){if(!alive||!foreground)return;long now=SystemClock.uptimeMillis();tick(now);invalidate();postOnAnimation(this);}};
    static final class Particle {float x,y,vx,vy,life,max,size;int color;}
    public GameView(Context c){super(c);prefs=c.getSharedPreferences("neon_blocks",Context.MODE_PRIVATE);best=prefs.getInt("best",0);muted=prefs.getBoolean("muted",false);sounds=new Sounds(c);setFocusable(true);setKeepScreenOn(true);setContentDescription("Geo Neon Blocks. Falling block puzzle. Use the controls or swipe on the playfield.");
        buttons[LEFT]=new RectF(14,653,88,713);buttons[RIGHT]=new RectF(94,653,168,713);buttons[DOWN]=new RectF(174,653,248,713);buttons[ROTATE]=new RectF(254,653,386,713);
        buttons[HOLD]=new RectF(14,721,100,780);buttons[CCW]=new RectF(106,721,192,780);buttons[DROP]=new RectF(198,721,386,780);
        buttons[PAUSE]=new RectF(310,22,348,60);buttons[SOUND]=new RectF(352,22,390,60);buttons[START]=new RectF(76,394,324,449);buttons[RESTART]=new RectF(76,458,324,507);
        setOnApplyWindowInsetsListener((v,insets)->{if(android.os.Build.VERSION.SDK_INT>=28&&insets.getDisplayCutout()!=null){android.view.DisplayCutout cut=insets.getDisplayCutout();setPadding(cut.getSafeInsetLeft(),cut.getSafeInsetTop(),cut.getSafeInsetRight(),cut.getSafeInsetBottom());}return insets;});
        drawX=e.x;drawY=e.y;lastFrame=SystemClock.uptimeMillis();postOnAnimation(loop);
    }
    boolean isPaused(){return paused||e.gameOver;}
    void pauseGame(){if(started&&!e.gameOver)paused=true;pressed=0;activePointer=-1;gesture=false;saveBest();invalidate();}
    void suspend(){if(started&&!e.gameOver)paused=true;foreground=false;pressed=0;activePointer=-1;gesture=false;removeCallbacks(loop);sounds.pause();saveBest();invalidate();}
    void wake(){if(!alive)return;foreground=true;sounds.resume();lastFrame=SystemClock.uptimeMillis();removeCallbacks(loop);postOnAnimation(loop);}
    void release(){alive=false;removeCallbacks(loop);saveBest();sounds.release();}
    private void saveBest(){if(e.score>best){best=e.score;prefs.edit().putInt("best",best).apply();}}
    private void reset(long now){e.reset();started=true;paused=false;clearing=null;clearUntil=0;shakeUntil=0;noticeUntil=0;particles.clear();gravity=now;groundedAt=-1;lockResets=0;drawX=e.x;drawY=e.y;previousLevel=1;pressed=0;}
    private void play(int sound){if(!muted)sounds.play(sound);}
    private void feedback(int key){pulse[key]=1;if(haptic)performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);}
    private boolean grounded(){return !e.fits(e.type,e.rotation,e.x,e.y+1);}
    private void moved(long now){if(!grounded()){groundedAt=-1;}else if(groundedAt>=0&&lockResets<15){groundedAt=now;lockResets++;}}
    private void action(int key,long now){feedback(key);
        if(key==SOUND){muted=!muted;prefs.edit().putBoolean("muted",muted).apply();if(!muted)play(Sounds.CLICK);return;}
        if(key==START){play(Sounds.CLICK);if(!started||e.gameOver)reset(now);else{paused=false;gravity=now;groundedAt=-1;lastFrame=now;}return;}
        if(key==RESTART){play(Sounds.CLICK);saveBest();reset(now);return;}
        if(key==PAUSE){if(started&&!e.gameOver){paused=!paused;gravity=now;groundedAt=-1;play(Sounds.CLICK);}return;}
        if(!started||paused||e.gameOver||clearing!=null)return;
        switch(key){
            case LEFT:case RIGHT:if(e.move(key==LEFT?-1:1,0)){play(Sounds.MOVE);moved(now);}break;
            case DOWN:if(e.softDrop()){play(Sounds.MOVE);gravity=now;}else if(groundedAt<0)groundedAt=now;break;
            case ROTATE:case CCW:if(e.rotate(key==ROTATE?1:-1)){play(Sounds.ROTATE);moved(now);}break;
            case HOLD:if(e.hold()){play(Sounds.HOLD);newPiece(now);if(e.gameOver)over(now);}break;
            case DROP: int oldY=e.y, landing=e.ghostY();for(int cell:Engine.shape(e.type,e.rotation))if(landing+cell/4>=0)burst(BX+(e.x+cell%4+.5f)*CELL,BY+(landing+cell/4+.7f)*CELL,COLORS[e.type],4);if(landing-oldY>3)shakeUntil=now+100;handleLock(e.hardDrop(),now,true);break;
        }saveBest();
    }
    private void newPiece(long now){drawX=e.x;drawY=e.y;gravity=now;groundedAt=-1;lockResets=0;}
    private void over(long now){saveBest();play(Sounds.OVER);noticeUntil=0;pressed=0;}
    private void handleLock(Engine.Lock result,long now,boolean hard){play(Sounds.DROP);newPiece(now);if(result!=null&&result.count>0){clearing=result;clearCount=result.count;clearUntil=now+320;shakeUntil=now+230;for(int row:result.rows)for(int col=0;col<Engine.W;col++)burst(BX+(col+.5f)*CELL,BY+(row+.5f)*CELL,COLORS[result.before[row][col]-1],5);play(Sounds.CLEAR);notice=(result.count==4?"QUAD!":result.count==3?"TRIPLE!":result.count==2?"DOUBLE!":"LINE CLEAR!")+"  +"+result.gained;noticeUntil=now+1200;if(e.level>previousLevel){previousLevel=e.level;play(Sounds.LEVEL);notice="LEVEL "+e.level+"  •  "+notice;noticeUntil=now+1800;}}if(e.gameOver)over(now);saveBest();}
    private void burst(float x,float y,int color,int n){for(int i=0;i<n&&particles.size()<320;i++){Particle a=new Particle();a.x=x;a.y=y;a.vx=(rand.nextFloat()-.5f)*220;a.vy=-30-rand.nextFloat()*160;a.max=a.life=.25f+rand.nextFloat()*.45f;a.size=2+rand.nextFloat()*4;a.color=color;particles.add(a);}}
    private void tick(long now){float dt=Math.min(.05f,Math.max(0,(now-lastFrame)/1000f));lastFrame=now;
        for(int i=0;i<pulse.length;i++)pulse[i]=Math.max(0,pulse[i]-dt*5);
        if(started&&!paused){for(Iterator<Particle> it=particles.iterator();it.hasNext();){Particle a=it.next();a.life-=dt;if(a.life<=0){it.remove();continue;}a.x+=a.vx*dt;a.y+=a.vy*dt;a.vy+=340*dt;}}
        if(!started||paused)return;
        if(clearing!=null){if(now>=clearUntil){clearing=null;gravity=now;}else return;}
        if(e.gameOver)return;
        if((pressed==LEFT||pressed==RIGHT||pressed==DOWN)&&now>=repeatAt){action(pressed,now);repeatAt=now+(pressed==DOWN?45:75);}
        if(now-gravity>=e.gravityMs()){e.move(0,1);gravity=now;}
        if(grounded()){if(groundedAt<0)groundedAt=now;else if(now-groundedAt>=480)handleLock(e.lock(),now,false);}else groundedAt=-1;
        float easing=1-(float)Math.pow(.0005,dt);drawX+=(e.x-drawX)*easing;drawY+=(e.y-drawY)*easing;
        if(Math.abs(e.x-drawX)<.015)drawX=e.x;if(Math.abs(e.y-drawY)<.015)drawY=e.y;
    }
    @Override protected void onSizeChanged(int w,int h,int ow,int oh){layoutSpace();}
    private void layoutSpace(){float w=Math.max(1,getWidth()-getPaddingLeft()-getPaddingRight()),h=Math.max(1,getHeight()-getPaddingTop()-getPaddingBottom());scale=Math.min(w/DW,h/DH);ox=getPaddingLeft()+(w-DW*scale)/2;oy=getPaddingTop()+(h-DH*scale)/2;}
    private int shade(int color,float amount){return Color.rgb(Math.max(0,Math.min(255,(int)(Color.red(color)+(amount>0?255-Color.red(color):Color.red(color))*amount))),Math.max(0,Math.min(255,(int)(Color.green(color)+(amount>0?255-Color.green(color):Color.green(color))*amount))),Math.max(0,Math.min(255,(int)(Color.blue(color)+(amount>0?255-Color.blue(color):Color.blue(color))*amount))));}
    private void fill(int c){p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(c);p.setAlpha(255);p.setColor(c);}
    private void round(Canvas c,float l,float t,float r,float b,float rad,int color){fill(color);rr.set(l,t,r,b);c.drawRoundRect(rr,rad,rad,p);}
    private void outline(Canvas c,float l,float t,float r,float b,float rad,int color,float width){fill(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(width);rr.set(l,t,r,b);c.drawRoundRect(rr,rad,rad,p);p.setStyle(Paint.Style.FILL);}
    private void label(Canvas c,String s,float x,float y,float size,int color,boolean heavy,Paint.Align align){fill(color);p.setTypeface(heavy?bold:normal);p.setTextSize(size);p.setTextAlign(align);c.drawText(s,x,y,p);}
    private void center(Canvas c,String s,float x,float y,float size,int color,boolean heavy){label(c,s,x,y,size,color,heavy,Paint.Align.CENTER);}
    private void gradient(Canvas c,float l,float t,float r,float b,float rad,int a,int z){fill(a);p.setShader(new LinearGradient(l,t,r,b,a,z,Shader.TileMode.CLAMP));rr.set(l,t,r,b);c.drawRoundRect(rr,rad,rad,p);p.setShader(null);}
    private void poly(Canvas c,int color,float... pts){fill(color);path.reset();path.moveTo(pts[0],pts[1]);for(int i=2;i<pts.length;i+=2)path.lineTo(pts[i],pts[i+1]);path.close();c.drawPath(path,p);}
    private void block(Canvas c,float x,float y,float s,int color,boolean ghost){float gap=Math.max(.7f,s*.055f);x+=gap;y+=gap;s-=gap*2;float d=s*.18f;
        if(ghost){round(c,x,y,x+s,y+s,2,(color&0xffffff)|0x16000000);outline(c,x+.6f,y+.6f,x+s-.6f,y+s-.6f,2,(color&0xffffff)|0x99000000,1.1f);return;}
        round(c,x,y+1.5f,x+s,y+s+1.5f,3,0x99000000);gradient(c,x,y,x+s,y+s,3,shade(color,.35f),shade(color,-.43f));
        poly(c,shade(color,.52f),x+2,y+2,x+s-2,y+2,x+s-d,y+d,x+d,y+d);
        poly(c,shade(color,-.46f),x+s-2,y+2,x+s-2,y+s-2,x+s-d,y+s-d,x+s-d,y+d);
        poly(c,shade(color,-.58f),x+2,y+s-2,x+s-2,y+s-2,x+s-d,y+s-d,x+d,y+s-d);
        poly(c,shade(color,.12f),x+2,y+2,x+d,y+d,x+d,y+s-d,x+2,y+s-2);
        gradient(c,x+d,y+d,x+s-d,y+s-d,1.6f,shade(color,.20f),shade(color,-.13f));outline(c,x+.6f,y+.6f,x+s-.6f,y+s-.6f,3,shade(color,.13f),.55f);
        if(s>16)round(c,x+d+1,y+d+1,x+s-d-1,y+d+2.1f,1,0x50ffffff);
    }
    private void mini(Canvas c,int type,float cx,float cy,float s){if(type<0){center(c,"—",cx,cy+5,18,MUTED,false);return;}int[] sh=Engine.shape(type,0);int minx=4,maxx=0,miny=4,maxy=0;for(int v:sh){minx=Math.min(minx,v%4);maxx=Math.max(maxx,v%4);miny=Math.min(miny,v/4);maxy=Math.max(maxy,v/4);}float x=cx-(maxx-minx+1)*s/2-minx*s,y=cy-(maxy-miny+1)*s/2-miny*s;for(int v:sh)block(c,x+v%4*s,y+v/4*s,s,COLORS[type],false);}
    private void piece(Canvas c,int type,int rotation,float x,float y,boolean ghost){for(int v:Engine.shape(type,rotation)){float r=y+v/4;if(r>=-.99f)block(c,BX+(x+v%4)*CELL,BY+r*CELL,CELL,COLORS[type],ghost);}}
    private void panel(Canvas c,float l,float t,float r,float b){gradient(c,l,t,r,b,11,0xff17233d,0xff10182e);outline(c,l,t,r,b,11,0xff2b3b59,1);}
    private void stat(Canvas c,String name,String value,float l,float r,int color){panel(c,l,79,r,139);center(c,name,(l+r)/2,98,9,MUTED,true);center(c,value,(l+r)/2,124,value.length()>7?15:20,color,true);}
    private void button(Canvas c,int id,String title,String sub,boolean primary){RectF b=buttons[id];float anim=pulse[id];float shrink=(pressed==id?2:0)+anim*1.3f;float l=b.left+shrink,t=b.top+shrink,r=b.right-shrink,bot=b.bottom-shrink;boolean disabled=id==HOLD&&e.holdUsed;int top=primary?0xff165c77:0xff21324f, bottom=primary?0xff12374e:0xff111c32;if(disabled){top=0xff151e30;bottom=0xff101625;}if(anim>0){top=shade(top,anim*.22f);bottom=shade(bottom,anim*.12f);}round(c,l,t+3,r,bot+3,12,0xff050915);gradient(c,l,t,r,bot,12,top,bottom);outline(c,l,t,r,bot,12,primary?0xff4bb5d0:0xff334b6c,1);float cx=(l+r)/2,cy=(t+bot)/2;center(c,title,cx,cy+(sub.isEmpty()?5:0),id==PAUSE||id==SOUND?14:17,disabled?MUTED:WHITE,true);if(!sub.isEmpty())center(c,sub,cx,cy+15,9,primary?0xffb3f5ff:MUTED,true);}
    @Override protected void onDraw(Canvas c){super.onDraw(c);layoutSpace();long now=SystemClock.uptimeMillis();c.drawColor(0xff080d1c);c.save();c.translate(ox,oy);c.scale(scale,scale);
        fill(0xff0a1024);p.setShader(new LinearGradient(0,0,400,800,0xff182641,0xff080c1c,Shader.TileMode.CLAMP));c.drawRect(0,0,DW,DH,p);p.setShader(null);
        fill(0xff15223b);for(int i=0;i<44;i++){float xx=(i*113+19)%400, yy=(i*197+29)%800;c.drawCircle(xx,yy,1+(i%3)*.35f,p);}
        label(c,"GEO",15,28,10,CYAN,true,Paint.Align.LEFT);label(c,"NEON BLOCKS",15,54,25,WHITE,true,Paint.Align.LEFT);
        button(c,PAUSE,paused?"▶":"Ⅱ","",false);button(c,SOUND,muted?"OFF":"SFX","",false);
        stat(c,"SCORE",String.valueOf(e.score),14,138,WHITE);stat(c,"BEST",String.valueOf(Math.max(best,e.score)),144,266,CYAN);stat(c,"LEVEL",String.valueOf(e.level),272,330,WHITE);stat(c,"LINES",String.valueOf(e.lines),336,386,WHITE);
        panel(c,12,170,77,253);center(c,"HOLD",44.5f,185,10,MUTED,true);mini(c,e.hold,44.5f,218,13);if(e.holdUsed)center(c,"USED",44.5f,247,8,MUTED,true);
        panel(c,323,170,388,347);center(c,"NEXT",355.5f,185,10,MUTED,true);for(int i=0;i<3;i++){mini(c,e.next(i),355.5f,213+i*52,13);if(i<2){fill(0xff263650);c.drawRect(331,238+i*52,380,239+i*52,p);}}
        panel(c,12,266,77,344);center(c,"COMBO",44.5f,285,9,MUTED,true);center(c,e.combo>0?"x"+(e.combo+1):"—",44.5f,313,20,CYAN,true);
        panel(c,12,357,77,426);center(c,"SPEED",44.5f,375,9,MUTED,true);for(int i=0;i<5;i++)round(c,21+i*9,392,27+i*9,410,2,i<Math.min(5,1+(e.level-1)/2)?CYAN:0xff2b3b59);
        c.save();if(!paused&&now<shakeUntil)c.translate((float)Math.sin(now*.15)*2.4f,(float)Math.cos(now*.11)*1.6f);
        round(c,BX-5,BY-5,BX+230+5,BY+460+5,8,0xff203350);outline(c,BX-5,BY-5,BX+235,BY+465,8,0xff4c7997,1);round(c,BX,BY,BX+230,BY+460,3,0xff080e20);
        c.save();c.clipRect(BX,BY,BX+230,BY+460);fill(0xff152239);p.setStrokeWidth(.65f);for(int i=1;i<10;i++)c.drawLine(BX+i*CELL,BY,BX+i*CELL,BY+460,p);for(int i=1;i<20;i++)c.drawLine(BX,BY+i*CELL,BX+230,BY+i*CELL,p);
        int[][] board=clearing==null?e.board:clearing.before;for(int row=0;row<Engine.H;row++)for(int col=0;col<Engine.W;col++)if(board[row][col]>0)block(c,BX+col*CELL,BY+row*CELL,CELL,COLORS[board[row][col]-1],false);
        if(clearing==null&&started&&!e.gameOver){piece(c,e.type,e.rotation,e.x,e.ghostY(),true);piece(c,e.type,e.rotation,drawX,drawY,false);}
        if(clearing!=null){float f=Math.max(0,Math.min(1,(clearUntil-now)/320f));for(int row:clearing.rows){fill(((int)(190*f)<<24)|0xffffff);c.drawRect(BX,BY+row*CELL,BX+230,BY+(row+1)*CELL,p);float beam=(1-f)*230;round(c,BX+115-beam/2,BY+row*CELL+9,BX+115+beam/2,BY+row*CELL+14,2,CYAN);}}
        c.restore();c.restore();
        for(Particle a:particles){int alpha=(int)(255*Math.max(0,a.life/a.max));fill((a.color&0xffffff)|(alpha<<24));c.drawRoundRect(a.x,a.y,a.x+a.size,a.y+a.size,1,1,p);}
        if(now<noticeUntil&&!paused){round(c,54,143,346,166,8,0xee182b42);center(c,notice,200,159,11,CYAN,true);}else center(c,"SWIPE  •  TAP  •  DROP",200,158,10,MUTED,true);
        float progress=(e.lines%10)/10f;round(c,85,637,315,642,3,0xff26344e);if(progress>0)round(c,85,637,85+230*progress,642,3,CYAN);
        button(c,LEFT,"‹","LEFT",false);button(c,RIGHT,"›","RIGHT",false);button(c,DOWN,"↓","SOFT DROP",false);button(c,ROTATE,"↻","ROTATE",false);button(c,HOLD,"HOLD","SWAP",false);button(c,CCW,"↺","REVERSE",false);button(c,DROP,"⇊  DROP","HARD DROP",true);
        if(!started||paused||e.gameOver){round(c,0,0,400,800,0,0xaa080d1b);panel(c,48,266,352,532);outline(c,48,266,352,532,11,0xff477393,1.4f);center(c,!started?"READY TO STACK?":e.gameOver?"GAME OVER":"PAUSED",200,311,24,WHITE,true);center(c,!started?"A neon falling-block puzzle":e.gameOver?"FINAL SCORE  "+e.score:"Your game is on hold",200,339,13,MUTED,false);center(c,!started?"Clear lines. Build combos. Level up.":"BEST SCORE  "+Math.max(best,e.score),200,363,11,CYAN,true);button(c,START,!started?"PLAY":e.gameOver?"PLAY AGAIN":"RESUME","",true);if(started&&!e.gameOver)button(c,RESTART,"RESTART","",false);else center(c,"Offline play  •  Original arcade sounds",200,482,11,MUTED,false);}
        if(!started||paused||e.gameOver)button(c,SOUND,muted?"OFF":"SFX","",false);
        c.restore();
    }
    private int hit(float x,float y){if(!started||paused||e.gameOver){if(buttons[SOUND].contains(x,y))return SOUND;if(buttons[START].contains(x,y))return START;if(started&&!e.gameOver&&buttons[RESTART].contains(x,y))return RESTART;return 0;}for(int i=1;i<buttons.length;i++)if(i!=START&&i!=RESTART&&buttons[i].contains(x,y))return i;return 0;}
    @Override public boolean performClick(){super.performClick();return true;}
    @Override public boolean onTouchEvent(MotionEvent event){int kind=event.getActionMasked(),index=event.getActionIndex();long now=SystemClock.uptimeMillis();
        if(kind==MotionEvent.ACTION_DOWN){activePointer=event.getPointerId(index);float x=(event.getX(index)-ox)/scale,y=(event.getY(index)-oy)/scale;downX=anchorX=x;downY=anchorY=y;gestureMoved=false;pressed=hit(x,y);gesture=pressed==0&&started&&!paused&&!e.gameOver&&x>=BX&&x<=BX+230&&y>=BY&&y<=BY+460;if(pressed!=0){action(pressed,now);repeatAt=now+175;performClick();}invalidate();return true;}
        if(kind==MotionEvent.ACTION_MOVE){int i=event.findPointerIndex(activePointer);if(i<0)return true;float x=(event.getX(i)-ox)/scale,y=(event.getY(i)-oy)/scale;if(gesture&&!paused&&!e.gameOver){float dx=x-anchorX,dy=y-anchorY;if(Math.abs(dx)>=20&&Math.abs(dx)>=Math.abs(dy)*.65f){int steps=Math.min(6,(int)(Math.abs(dx)/20));for(int s=0;s<steps;s++)action(dx<0?LEFT:RIGHT,now);anchorX+=Math.signum(dx)*steps*20;anchorY=y;gestureMoved=true;}else if(dy>=23){int steps=Math.min(8,(int)(dy/23));for(int s=0;s<steps;s++)action(DOWN,now);anchorY+=steps*23;anchorX=x;gestureMoved=true;}else if(dy<-45){action(HOLD,now);gestureMoved=true;gesture=false;}}return true;}
        if(kind==MotionEvent.ACTION_UP||(kind==MotionEvent.ACTION_POINTER_UP&&event.getPointerId(index)==activePointer)){float x=(event.getX(index)-ox)/scale,y=(event.getY(index)-oy)/scale;if(gesture){float dx=x-downX,dy=y-downY;long duration=event.getEventTime()-event.getDownTime();if(dy>85&&Math.abs(dx)<55&&duration<220)action(DROP,now);else if(!gestureMoved&&Math.abs(dx)<15&&Math.abs(dy)<15)action(ROTATE,now);}pressed=0;gesture=false;activePointer=-1;invalidate();return true;}
        if(kind==MotionEvent.ACTION_CANCEL){pressed=0;gesture=false;activePointer=-1;return true;}return true;
    }
}
