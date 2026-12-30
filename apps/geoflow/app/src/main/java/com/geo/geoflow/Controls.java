package com.geo.geoflow;

import android.graphics.*;
import android.text.TextUtils;
import java.util.List;
import android.view.*;
import android.widget.*;
import static android.view.WindowManager.LayoutParams.*;
import static com.geo.geoflow.Ui.*;

/** Both windows exist only during a visible, user-initiated session. */
final class Controls {
    final FlowService service;
    final WindowManager windows;
    final Ui ui;
    private LinearLayout bar;
    private TextView state, toggle;
    private View glass;
    private WindowManager.LayoutParams position;
    private final Point size = new Point();
    private final int rotation;
    private TextView markCount;

    Controls(FlowService service) {
        this.service=service;
        ui=new Ui(service);
        windows=service.getSystemService(WindowManager.class);
        windows.getDefaultDisplay().getRealSize(size);
        rotation=windows.getDefaultDisplay().getRotation();
    }
    Point display() {
        Point p=new Point();
        windows.getDefaultDisplay().getRealSize(p);
        return p;
    }
    boolean sameDisplay() { return size.equals(display()) && rotation==windows.getDefaultDisplay().getRotation(); }

    void show(boolean picking,boolean batch) {
        bar=ui.col(); ui.pad(bar,5,4);
        LinearLayout topRow=ui.row();
        bar.addView(topRow);
        bar.setBackground(ui.shape(0xfa142032,19,0xff516477));
        position=new WindowManager.LayoutParams(WRAP_CONTENT,WRAP_CONTENT,TYPE_ACCESSIBILITY_OVERLAY,
                FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        position.gravity=Gravity.TOP|Gravity.START;
        position.x=ui.dp(10); position.y=ui.dp(16);
        state=new TextView(service) {
            int left,top;
            float x,y;
            boolean moved;
            @Override public boolean performClick() {
                super.performClick();
                if(bar!=null){
                    position.y=position.y>size.y/2?ui.dp(16):size.y-bar.getHeight();
                    windows.updateViewLayout(bar,position);
                }
                return true;
            }
            @Override public boolean onTouchEvent(MotionEvent e) {
                if (e.getActionMasked()==MotionEvent.ACTION_DOWN) {
                    left=position.x;top=position.y;x=e.getRawX();y=e.getRawY();moved=false;
                } else if(e.getActionMasked()==MotionEvent.ACTION_MOVE && bar!=null) {
                    if(Math.hypot(e.getRawX()-x,e.getRawY()-y)<ui.dp(4) && !moved)return true;
                    moved=true;
                    position.x=Math.max(0,Math.min(size.x-bar.getWidth(),left+Math.round(e.getRawX()-x)));
                    position.y=Math.max(0,Math.min(size.y-bar.getHeight(),top+Math.round(e.getRawY()-y)));
                    windows.updateViewLayout(bar,position);
                } else if(e.getActionMasked()==MotionEvent.ACTION_UP && !moved)performClick();
                return true;
            }
        };
        state.setText(R.string.app_name);state.setTextSize(12);state.setTextColor(MINT);
        state.setGravity(Gravity.CENTER);state.setMaxLines(2);state.setClickable(true);
        state.setEllipsize(TextUtils.TruncateAt.END);
        state.setContentDescription("I-tap o i-drag para ilipat ang mga kontrol");
        topRow.addView(state,Math.max(ui.dp(54),Math.min(size.x-ui.dp(213),ui.dp(102))),ui.dp(48));
        toggle=ui.primary(picking ? "Piliin" : "Pause",service::toggle);
        toggle.setTextSize(14); ui.pad(toggle,10,8);
        topRow.addView(toggle); ui.gap(topRow,5);
        TextView stop=ui.btn("Stop",0xff502831,0xffffb6ae,service::stopByUser);
        stop.setTextSize(14); ui.pad(stop,10,8); topRow.addView(stop);
        if(batch){
            LinearLayout row=ui.row();
            markCount=ui.txt("0",14,CORAL,true);markCount.setGravity(Gravity.CENTER);
            row.addView(markCount,ui.dp(44),ui.dp(46));
            TextView undo=ui.alt("Undo",service::undoMark);
            TextView done=ui.btn("Tapos",TILE,MINT,service::finishMarks);
            for(TextView v:new TextView[]{undo,done}){v.setTextSize(14);ui.pad(v,6,6);ui.grow(row,v,4);}
            ui.put(bar,row,4);
        }
        windows.addView(bar,position);
    }
    void label(String message){ if(state!=null) state.setText(message); }
    void action(String text){ if(toggle!=null) toggle.setText(text); }
    boolean ready() { return bar!=null && bar.isAttachedToWindow() && bar.isShown() && bar.getWidth()>0; }

    private Rect area(View v) {
        int[] p=new int[2]; v.getLocationOnScreen(p);
        return new Rect(p[0],p[1],p[0]+v.getWidth(),p[1]+v.getHeight());
    }
    static boolean crosses(Rect area,int x,int y,int x2,int y2) {
        int steps=1+Math.max(Math.abs(x2-x),Math.abs(y2-y))/3;
        for (int i=0;i<=steps;i++)
            if(area.contains(x+(x2-x)*i/steps, y+(y2-y)*i/steps))return true;
        return false;
    }
    boolean moveAway(int x,int y,int x2,int y2) {
        Rect r=area(bar); r.inset(-ui.dp(5),-ui.dp(5));
        if (!crosses(r,x,y,x2,y2)) return false;
        position.x=r.centerX()>size.x/2?0:size.x-bar.getWidth();
        position.y=r.centerY()>size.y/2?0:size.y-bar.getHeight();
        windows.updateViewLayout(bar,position);
        return true;
    }

    void updateMarks(int count){
        if(markCount!=null)markCount.setText(String.valueOf(count));
        if(glass!=null)glass.invalidate();
    }

    void arm(boolean swipe,List<Routine.Step> marks) {
        if(glass!=null)return;
        glass=new View(service) {
            final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
            float x,y,x2,y2;
            boolean down;
            int duration;
            final int[] origin=new int[2];
            @Override protected void onDraw(Canvas c) {
                c.drawColor(0x30112233);
                pen.setColor(0x3978ebc2); pen.setStrokeWidth(1);
                for (int i=1;i<10;i++) {
                    c.drawLine(getWidth()*i/10f,0,getWidth()*i/10f,getHeight(),pen);
                    c.drawLine(0,getHeight()*i/10f,getWidth(),getHeight()*i/10f,pen);
                }
                if(marks!=null){
                    getLocationOnScreen(origin);
                    pen.setTextAlign(Paint.Align.CENTER);pen.setTextSize(ui.dp(12));
                    for(int i=0;i<marks.size();i++){
                        Routine.Step point=marks.get(i);
                        float sx=Routine.pixels(point.x,size.x)-origin[0];
                        float sy=Routine.pixels(point.y,size.y)-origin[1];
                        pen.setColor(MINT);pen.setStrokeWidth(ui.dp(3));
                        if(point.kind==Routine.Kind.SWIPE){
                            float ex=Routine.pixels(point.endX,size.x)-origin[0];
                            float ey=Routine.pixels(point.endY,size.y)-origin[1];
                            c.drawLine(sx,sy,ex,ey,pen);pen.setColor(CORAL);
                            c.drawCircle(ex,ey,ui.dp(6),pen);
                        }
                        pen.setColor(MINT);c.drawCircle(sx,sy,ui.dp(12),pen);
                        pen.setColor(INK);c.drawText(""+(i+1),sx,sy+ui.dp(4),pen);
                    }
                }
                if(!down)return;
                pen.setColor(MINT); pen.setStrokeWidth(ui.dp(2));
                c.drawLine(x,y,x2,y2,pen);
                c.drawCircle(x,y,ui.dp(6),pen); pen.setColor(CORAL);
                c.drawCircle(x2,y2,ui.dp(7),pen);
            }
            @Override public boolean performClick(){
                super.performClick();
                int[] p=new int[2]; getLocationOnScreen(p);
                service.captured(Routine.units(x+p[0],size.x),Routine.units(y+p[1],size.y),
                        Routine.units(x2+p[0],size.x),Routine.units(y2+p[1],size.y),
                        duration,Math.hypot(x2-x,y2-y)>=ui.dp(12));
                return true;
            }
            @Override public boolean onTouchEvent(MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        down=true; x=x2=event.getX(); y=y2=event.getY(); break;
                    case MotionEvent.ACTION_MOVE:
                        x2=event.getX(); y2=event.getY(); break;
                    case MotionEvent.ACTION_POINTER_DOWN:
                    case MotionEvent.ACTION_CANCEL:
                        down=false; break;
                    case MotionEvent.ACTION_UP:
                        if(!down)break;
                        down=false;
                        x2=event.getX(); y2=event.getY();
                        if(swipe && Math.hypot(x2-x,y2-y)<ui.dp(12)){
                            label("I-drag pa"); break;
                        }
                        duration=(int)Math.min(3000L,event.getEventTime()-event.getDownTime());
                        performClick();
                        break;
                }
                invalidate(); return true;
            }
        };
        WindowManager.LayoutParams params=new WindowManager.LayoutParams(MATCH_PARENT,MATCH_PARENT,
                TYPE_ACCESSIBILITY_OVERLAY,FLAG_NOT_FOCUSABLE | FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
        windows.removeViewImmediate(bar);
        windows.addView(glass,params);
        windows.addView(bar,position);
        label(marks!=null?"Tap / Swipe":swipe ? "I-drag" : "Mag-tap");
        action(marks!=null?"Iposisyon":"Bumalik");
    }
    void disarm() {
        if(glass!=null) remove(glass);
        glass=null;
    }
    private void remove(View v) {
        try{windows.removeViewImmediate(v);}catch(IllegalArgumentException ignored){}
    }
    void close() {
        disarm();
        if(bar!=null)remove(bar);
        bar=null; state=null; toggle=null;
    }
}
