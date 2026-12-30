package com.geo.geoflow;

import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import static com.geo.geoflow.Ui.*;

public final class PracticeActivity extends Activity {
    static boolean visible;
    private Ui ui;
    private TextView counter;
    private Surface surface;
    private EditText field;
    int taps, swipes;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ui=new Ui(this);
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        FrameLayout root=new FrameLayout(this);
        surface=new Surface();
        root.addView(surface,new FrameLayout.LayoutParams(MATCH,MATCH));
        LinearLayout copy=ui.col();
        if(Build.VERSION.SDK_INT>=30)ui.inset(copy);
        ui.put(copy,center("GEOFLOW    /    PRACTICE",12,MINT),92);
        ui.put(copy,center("Subukan dito",28,TEXT),13);
        counter=center(getString(R.string.practice_total,0,0),17,SUB);
        ui.put(copy,counter,10);
        field=ui.field("I-tap dito, saka piliin ang Resume","",false,false);
        field.setShowSoftInputOnFocus(false);
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setSaveEnabled(false);
        LinearLayout.LayoutParams input=new LinearLayout.LayoutParams(MATCH,WRAP);
        input.setMargins(ui.dp(24),ui.dp(14),ui.dp(24),0);
        copy.addView(field,input);resetField();
        copy.addView(new Space(this),new LinearLayout.LayoutParams(MATCH,0,1));
        TextView done=ui.primary("Bumalik sa GeoFlow",this::done);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(MATCH,WRAP);
        params.setMargins(ui.dp(24),0,ui.dp(24),ui.dp(24));
        copy.addView(done,params);
        root.addView(copy,new FrameLayout.LayoutParams(MATCH,MATCH));
        setContentView(root);
    }
    private void resetField(){
        FlowService service=FlowService.instance;
        field.setText("");field.clearFocus();
        field.setVisibility(service!=null && service.practiceField()?View.VISIBLE:View.GONE);
    }
    private TextView center(String s,int sp,int color){
        TextView t=ui.txt(s,sp,color,true);t.setGravity(Gravity.CENTER);return t;
    }
    private void done(){
        FlowService f=FlowService.instance;
        if(f!=null && f.busy())f.stopByUser();
        startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }
    @Override public void onNewIntent(Intent intent){
        super.onNewIntent(intent);taps=swipes=0;resetField();
        counter.setText(getString(R.string.practice_total,0,0));surface.reset();
    }
    @Override protected void onResume(){super.onResume();visible=true;}
    @Override protected void onPause(){visible=false;super.onPause();}

    private final class Surface extends View {
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        float x,y,a,b;
        boolean mark;
        Surface(){super(PracticeActivity.this);setBackgroundColor(INK);}
        void reset(){mark=false;invalidate();}
        @Override protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();
            pen.setStyle(Paint.Style.FILL);pen.setColor(LINE);
            int step=ui.dp(20);
            for(int i=w/2%step;i<w;i+=step)for(int j=h/2%step;j<h;j+=step)c.drawCircle(i,j,ui.dp(1),pen);
            pen.setColor(0xff153b3a);c.drawCircle(w/2f,h/2f,ui.dp(65),pen);
            pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(ui.dp(2));pen.setColor(MINT);
            c.drawCircle(w/2f,h/2f,ui.dp(50),pen);
            c.drawCircle(w/2f,h/2f,ui.dp(22),pen);
            pen.setStyle(Paint.Style.FILL); c.drawCircle(w/2f,h/2f,ui.dp(6),pen);
            if(mark){
                pen.setColor(CORAL);pen.setStrokeWidth(ui.dp(4));pen.setStrokeCap(Paint.Cap.ROUND);
                c.drawLine(x,y,a,b,pen);c.drawCircle(x,y,ui.dp(9),pen);c.drawCircle(a,b,ui.dp(9),pen);
            }
        }
        private void updateCounter(){
            counter.setText(getString(R.string.practice_total,taps,swipes));
            counter.setTextColor(MINT);counter.setAlpha(.4f);counter.animate().alpha(1).setDuration(230).start();
        }
        @Override public boolean performClick(){
            super.performClick();taps++;updateCounter();return true;
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            a=e.getX();b=e.getY();
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:x=a;y=b;mark=true;break;
                case MotionEvent.ACTION_UP:
                    if(Math.hypot(a-x,b-y)>ui.dp(14)){swipes++;updateCounter();}
                    else performClick();
                    break;
                case MotionEvent.ACTION_CANCEL:mark=false;break;
            }
            invalidate();return true;
        }
    }
}
