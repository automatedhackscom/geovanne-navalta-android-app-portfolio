package com.geo.geoflow;

import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import static com.geo.geoflow.Ui.*;

/** A local coordinate diagram. This view has no reference to the service or target apps. */
final class StepPreview extends View {
    private final Ui ui;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF phone=new RectF();
    private final Point screen=new Point();
    private Routine.Step step;
    private long since;

    StepPreview(Ui ui){
        super(ui.c);this.ui=ui;
        ui.c.getSystemService(android.view.WindowManager.class).getDefaultDisplay().getRealSize(screen);
        setBackground(ui.shape(INK,17,LINE));
    }
    void bind(Routine.Step step){
        this.step=step;since=SystemClock.uptimeMillis();
        setContentDescription(step.title()+" · "+step.description());invalidate();
    }
    @Override protected void onDraw(Canvas c){
        if(step==null || screen.y==0)return;
        float ratio=screen.x/(float)screen.y;
        float h=Math.min(getHeight()-ui.dp(26),(getWidth()-ui.dp(46))/ratio);
        float w=h*ratio,cx=getWidth()/2f,cy=getHeight()/2f;
        phone.set(cx-w/2,cy-h/2,cx+w/2,cy+h/2);
        pen.setStyle(Paint.Style.FILL);pen.setColor(TILE);
        c.drawRoundRect(phone,ui.dp(12),ui.dp(12),pen);
        pen.setStrokeWidth(1);pen.setColor(0x447f9eba);
        for(int i=1;i<10;i++){
            float px=phone.left+w*i/10f,py=phone.top+h*i/10f;
            c.drawLine(px,phone.top,px,phone.bottom,pen);
            c.drawLine(phone.left,py,phone.right,py,pen);
        }
        if(!step.gesture()){
            pen.setTextSize(ui.dp(13));pen.setColor(MINT);pen.setTextAlign(Paint.Align.CENTER);
            String word=step.kind==Routine.Kind.WAIT?Routine.time(step.duration):step.kind.name();
            c.drawText(word,cx,cy+ui.dp(5),pen);return;
        }
        float x=phone.left+w*step.x/10000f,y=phone.top+h*step.y/10000f;
        float u=phone.left+w*step.endX/10000f,v=phone.top+h*step.endY/10000f;
        float fraction=Math.min(1f,(SystemClock.uptimeMillis()-since)/700f);
        pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeWidth(ui.dp(3));pen.setColor(MINT);
        c.drawCircle(x,y,ui.dp(5),pen);
        if(step.kind==Routine.Kind.SWIPE){
            float a=x+(u-x)*fraction,b=y+(v-y)*fraction;
            c.drawLine(x,y,a,b,pen);pen.setColor(CORAL);c.drawCircle(a,b,ui.dp(5),pen);
            if(fraction>=1){
                double theta=Math.atan2(v-y,u-x);
                for(int side:new int[]{-1,1}){
                    double angle=theta+side*.6;
                    c.drawLine(u,v,u-ui.dp(10)*(float)Math.cos(angle),v-ui.dp(10)*(float)Math.sin(angle),pen);
                }
            }
        }else{
            pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(ui.dp(2));
            c.drawCircle(x,y,ui.dp(7)+ui.dp(8)*fraction,pen);
        }
        if(fraction<1)postInvalidateOnAnimation();
    }
}
