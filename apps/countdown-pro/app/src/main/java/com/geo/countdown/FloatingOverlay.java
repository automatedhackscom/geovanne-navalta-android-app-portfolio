package com.geo.countdown;

import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.math.BigInteger;

/** Same seconds-only ring as the main screen; never intercepts touches outside its bounds. */
final class FloatingOverlay {
    private final TimerService service;
    private final WindowManager wm;
    private WindowManager.LayoutParams params;
    private LinearLayout root;
    private OverlayRing ring;
    private TextView state,handle;
    private Button pause;
    private String signature="";
    FloatingOverlay(TimerService s){service=s;wm=s.getSystemService(WindowManager.class);}
    private int dp(float x){return (int)(x*service.getResources().getDisplayMetrics().density+.5f);}
    private android.content.SharedPreferences prefs(){return State.p(service);}
    private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private Button btn(String title,Runnable r){
        Button b=new Button(service);b.setText(title);b.setTextSize(12);b.setAllCaps(false);b.setTextColor(-1);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(4),0,dp(4),0);b.setBackground(shape(0xff293449,12));
        b.setOnClickListener(v->r.run());return b;
    }
    private void act(String a){
        TaskStore.Task t=service.store.active();if(t==null)return;
        service.startForegroundService(new Intent(service,TimerService.class).setAction(a).putExtra("task_id",t.id));
    }
    private void launch(){try{service.startActivity(new Intent(service,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}catch(RuntimeException ignored){}}
    private void create(){
        close();
        boolean compact=prefs().getBoolean("overlay_compact",false);
        int size=prefs().getInt("overlay_size",176);
        root=new LinearLayout(service);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(7),dp(4),dp(7),dp(7));
        root.setBackground(shape(prefs().getBoolean("light_mode",false)?0xff334054:0xff101522,20));
        root.setAlpha(prefs().getInt("overlay_opacity",95)/100f);
        LinearLayout top=new LinearLayout(service);top.setGravity(Gravity.CENTER_VERTICAL);
        handle=new TextView(service);handle.setTextColor(0xffb9c8dc);handle.setTextSize(11);handle.setText("GEO  •  Drag");
        top.addView(handle,new LinearLayout.LayoutParams(0,dp(34),1));handle.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(btn(compact?"+":"−",()->{prefs().edit().putBoolean("overlay_compact",!compact).apply();close();}),new LinearLayout.LayoutParams(dp(34),dp(34)));
        top.addView(btn("×",()->{prefs().edit().putBoolean("overlay_enabled",false).apply();close();}),new LinearLayout.LayoutParams(dp(34),dp(34)));
        root.addView(top);
        ring=new OverlayRing();root.addView(ring,new LinearLayout.LayoutParams(-1,dp(compact?70:size-22)));
        state=new TextView(service);state.setTextSize(11);state.setTextColor(0xff54e6c1);state.setGravity(Gravity.CENTER);
        root.addView(state);
        if(!compact){
            LinearLayout controls=new LinearLayout(service);
            pause=btn("Pause",()->{TaskStore.Task t=service.store.active();if(t!=null)act("PAUSED".equals(t.status)?"resume":"pause");});
            controls.addView(pause,new LinearLayout.LayoutParams(0,dp(38),1));
            controls.addView(btn("Stop",()->act("stop")),new LinearLayout.LayoutParams(0,dp(38),1));
            root.addView(controls);root.addView(btn("Open timer",this::launch),new LinearLayout.LayoutParams(-1,dp(34)));
        }else {pause=null;ring.setOnClickListener(v->launch());}
        params=new WindowManager.LayoutParams(dp(compact?144:size),-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
        params.gravity=Gravity.TOP|Gravity.LEFT;params.x=prefs().getInt("overlay_x",dp(8));params.y=prefs().getInt("overlay_y",dp(90));
        clamp();
        handle.setOnTouchListener(new View.OnTouchListener(){
            float x,y;int px,py;
            public boolean onTouch(View v,android.view.MotionEvent e){
                if(prefs().getBoolean("overlay_locked",false))return true;
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:x=e.getRawX();y=e.getRawY();px=params.x;py=params.y;return true;
                    case MotionEvent.ACTION_MOVE:params.x=px+(int)(e.getRawX()-x);params.y=py+(int)(e.getRawY()-y);clamp();layout();return true;
                    case MotionEvent.ACTION_UP:
                        if(prefs().getBoolean("overlay_snap",true)){Rect b=bounds();params.x=params.x<(b.width()-params.width)/2?0:Math.max(0,b.width()-params.width);}
                        clamp();layout();prefs().edit().putInt("overlay_x",params.x).putInt("overlay_y",params.y).apply();return true;
                }return true;
            }
        });
        try{wm.addView(root,params);}catch(RuntimeException e){root=null;ring=null;params=null;}
    }
    private Rect bounds(){
        if(android.os.Build.VERSION.SDK_INT>=30)return wm.getCurrentWindowMetrics().getBounds();
        android.util.DisplayMetrics m=new android.util.DisplayMetrics();wm.getDefaultDisplay().getRealMetrics(m);return new Rect(0,0,m.widthPixels,m.heightPixels);
    }
    private void clamp(){
        if(params==null)return;Rect b=bounds();params.x=Math.max(0,Math.min(params.x,Math.max(0,b.width()-params.width)));
        int height=root==null?dp(240):Math.max(dp(110),root.getHeight());
        params.y=Math.max(0,Math.min(params.y,Math.max(0,b.height()-height-dp(24))));
    }
    private void layout(){if(root!=null)try{wm.updateViewLayout(root,params);}catch(RuntimeException ignored){}}
    void update(TaskStore.Task t){
        if(!prefs().getBoolean("overlay_enabled",false)||!Settings.canDrawOverlays(service)){close();return;}
        String sig=prefs().getInt("overlay_size",176)+":"+prefs().getInt("overlay_opacity",95)+":"+prefs().getBoolean("overlay_compact",false)+":"+prefs().getBoolean("light_mode",false);
        if(root==null||!signature.equals(sig)){create();signature=sig;}
        if(root==null)return;
        clamp();layout();
        state.setText(t.status+(CaptureService.armed()?" • CAPTURE ON":""));
        handle.setText(prefs().getBoolean("overlay_locked",false)?"GEO • Locked":"GEO • Drag");
        if(pause!=null){pause.setText("PAUSED".equals(t.status)?"Resume":"Pause");pause.setEnabled("RUNNING".equals(t.status)||"PAUSED".equals(t.status));}
        ring.rem=State.remaining(service,t);ring.total=SecondsMath.ms(t.seconds);ring.done="COMPLETED".equals(t.status);ring.invalidate();
    }
    void close(){if(root!=null)try{wm.removeView(root);}catch(RuntimeException ignored){}root=null;ring=null;params=null;pause=null;}
    private final class OverlayRing extends View{
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);BigInteger rem=BigInteger.ZERO,total=BigInteger.ZERO;boolean done;
        OverlayRing(){super(service);setContentDescription("Countdown remaining seconds");}
        protected void onDraw(Canvas c){
            float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)-dp(9);
            if(r<=0)return;
            p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(dp(6));p.setColor(0xff293449);c.drawCircle(x,y,r,p);
            p.setColor(done?0xffff647c:prefs().getInt("ring_color",0xff54e6c1));c.drawArc(x-r,y-r,x+r,y+r,-90,360*SecondsMath.fraction(rem,total),false,p);
            String s=State.format(rem);if(s.length()>18)s=s.substring(0,15)+"…";
            p.setStyle(Paint.Style.FILL);p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Typeface.create("sans-serif-medium",0));p.setColor(-1);p.setTextSize(dp(29));
            if(p.measureText(s)>r*1.75f)p.setTextSize(p.getTextSize()*r*1.75f/p.measureText(s));c.drawText(s,x,y+dp(3),p);
            p.setTextSize(dp(10));p.setColor(0xffb9c8dc);c.drawText("SECONDS",x,y+dp(19),p);
            setContentDescription(State.format(rem)+" seconds");
        }
    }
}
