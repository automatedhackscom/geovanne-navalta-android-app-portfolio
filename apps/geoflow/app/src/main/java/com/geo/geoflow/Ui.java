package com.geo.geoflow;

import android.animation.*;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Build;
import android.text.InputFilter;
import android.text.InputType;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;

final class Ui {
    static final int INK=0xff0b111c, CARD=0xff151f2f, TILE=0xff202e42, LINE=0xff2a394e,
            TEXT=0xfff2f6fc, SUB=0xffb0bfd2, MINT=0xff78ebc2, CORAL=0xffffac7c, RED=0xffff928e,
            BLUE=0xffa2c5ff, DARK=0xff0c2b25;
    static final int MATCH=-1, WRAP=-2;
    final Context c;
    Ui(Context c) { this.c=c; }
    int dp(int n) { return Math.round(c.getResources().getDisplayMetrics().density*n); }
    void pad(View v,int x,int y) { v.setPadding(dp(x),dp(y),dp(x),dp(y)); }
    LinearLayout col() { LinearLayout v=new LinearLayout(c); v.setOrientation(LinearLayout.VERTICAL); return v; }
    LinearLayout row() { LinearLayout v=new LinearLayout(c); v.setGravity(Gravity.CENTER_VERTICAL); return v; }
    LinearLayout panel() {
        LinearLayout v=col(); pad(v,16,16); v.setBackground(shape(CARD,22,LINE)); return v;
    }
    void put(LinearLayout parent,View child,int marginTop) {
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(MATCH,WRAP);
        p.topMargin=dp(marginTop); parent.addView(child,p);
    }
    void grow(LinearLayout parent, View child, int left) {
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,WRAP,1);
        p.leftMargin=dp(left); parent.addView(child,p);
    }
    void gap(LinearLayout parent,int width) { parent.addView(new Space(c),dp(width),1); }
    TextView txt(String s,int sp,int color,boolean bold) {
        TextView t=new TextView(c);
        t.setText(s); t.setTextColor(color); t.setTextSize(TypedValue.COMPLEX_UNIT_SP,sp);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        t.setIncludeFontPadding(false); t.setLineSpacing(dp(2),1);
        return t;
    }
    TextView kicker(String s,int color) {
        TextView t=txt(s,11,color,true); t.setLetterSpacing(.12f); return t;
    }
    GradientDrawable shape(int color,int radius,int edge) {
        GradientDrawable s=new GradientDrawable();
        s.setColor(color); s.setCornerRadius(dp(radius));
        if(edge!=0)s.setStroke(Math.max(1,dp(1)),edge);
        return s;
    }
    void click(View v, int bg,int radius, int edge, Runnable r) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(bg==MINT?0x33000000:0x40bce9ff),
                shape(bg,radius,edge),shape(Color.WHITE,radius,0)));
        v.setFocusable(true); v.setClickable(true);
        v.setOnClickListener(a -> { a.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); r.run(); });
        StateListAnimator presses=new StateListAnimator();
        presses.addState(new int[]{android.R.attr.state_pressed},scale(v,.973f,75));
        presses.addState(new int[0],scale(v,1f,135));
        v.setStateListAnimator(presses);
    }
    private ObjectAnimator scale(View v, float target, long duration) {
        return ObjectAnimator.ofPropertyValuesHolder(v,
                PropertyValuesHolder.ofFloat(View.SCALE_X,target),
                PropertyValuesHolder.ofFloat(View.SCALE_Y,target)).setDuration(duration);
    }
    TextView btn(String s, int bg, int fg, Runnable r) {
        TextView t=txt(s,15,fg,true);
        t.setGravity(Gravity.CENTER); t.setMinHeight(dp(49)); pad(t,13,12);
        click(t,bg,15,0,r);
        t.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host,info);
                info.setClassName(Button.class.getName());
            }
        });
        return t;
    }
    TextView primary(String s,Runnable r) { return btn(s,MINT,DARK,r); }
    TextView alt(String s,Runnable r) { return btn(s,TILE,TEXT,r); }
    EditText field(String hint,String value,boolean numeric,boolean decimal) {
        EditText e=new EditText(c); e.setSingleLine(true);
        e.setHint(hint); e.setContentDescription(hint);
        if(numeric) e.setInputType(InputType.TYPE_CLASS_NUMBER | (decimal?InputType.TYPE_NUMBER_FLAG_DECIMAL:0));
        else e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(numeric?7:60)});
        e.setText(value); e.setTextSize(16); e.setTextColor(TEXT); e.setHintTextColor(SUB);
        e.setSelectAllOnFocus(true); e.setMinHeight(dp(48)); pad(e,12,10);
        e.setBackground(shape(INK,13,LINE)); return e;
    }
    void inset(View v) {
        v.setOnApplyWindowInsetsListener((a,i)->{
            if(Build.VERSION.SDK_INT>=30) {
                Insets z=i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                a.setPadding(z.left,z.top,z.right,z.bottom);
            } else a.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                    i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
    }
    View symbol(String name,int color) {
        View icon=new View(c) {
            final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            final Path path=new Path();
            private void line(Canvas a,float... pts) {
                path.reset(); path.moveTo(pts[0],pts[1]);
                for(int i=2;i<pts.length;i+=2) path.lineTo(pts[i],pts[i+1]);
                a.drawPath(path,p);
            }
            @Override protected void onDraw(Canvas a) {
                a.save(); a.scale(getWidth()/40f,getHeight()/40f); a.translate(8,8);
                p.setColor(color); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.85f);
                p.setStrokeJoin(Paint.Join.ROUND); p.setStrokeCap(Paint.Cap.ROUND);
                switch (name) {
                    case "OPEN":
                        a.drawRoundRect(3,7,17,21,3,3,p);
                        line(a,11,13,21,3); line(a,13,3,21,3,21,11); break;
                    case "TAP":
                        a.drawCircle(10,10,7,p); a.drawCircle(10,10,2,p);
                        line(a,10,10,21,15,17,17,15,21,10,10); break;
                    case "SWIPE":
                        line(a,7,16,7,3,3,7); line(a,7,3,11,7);
                        line(a,17,8,17,21,13,17); line(a,17,21,21,17); break;
                    case "TEXT": line(a,4,7,4,4,20,4,20,7);line(a,12,4,12,20);line(a,8,20,16,20);break;
                    case "PAUSE": line(a,8,5,8,19);line(a,16,5,16,19);break;
                    case "BACK": line(a,10,5,3,12,10,19); line(a,3,12,21,12); break;
                    case "NEXT": line(a,9,6,15,12,9,18); break;
                    case "WAIT":
                        a.drawCircle(12,12,9,p); line(a,12,7,12,12,16,14); break;
                    case "ADD": line(a,12,4,12,20); line(a,4,12,20,12); break;
                    case "PLAY":
                        p.setStyle(Paint.Style.FILL); line(a,6,3,21,12,6,21,6,3); break;
                    case "EDIT": line(a,4,16,16,4,20,8,8,20,3,21,4,16); line(a,13,7,17,11); break;
                    default:
                        a.drawRoundRect(4,3,20,21,6,6,p); line(a,8,12,11,15,16,9);
                }
                a.restore();
            }
        };
        icon.setBackground(shape((color&0xffffff)|0x19000000,13,0));
        return icon;
    }
    View art() {
        return new View(c) {
            final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            final Path route=new Path();
            @Override protected void onDraw(Canvas a) {
                a.save(); a.scale(getWidth()/104f,getHeight()/94f);
                p.setColor(0x335fcfae);
                for(int x=6;x<105;x+=12) for(int y=6;y<95;y+=12) a.drawCircle(x,y,1,p);
                p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(3.4f);
                p.setColor(MINT);
                route.reset(); route.moveTo(18,73); route.lineTo(18,52);
                route.cubicTo(18,26,81,66,81,30); route.lineTo(81,18); a.drawPath(route,p);
                a.drawCircle(18,73,9,p); a.drawCircle(81,18,10,p);
                p.setStyle(Paint.Style.FILL); p.setColor(CORAL);
                a.drawCircle(81,18,5,p); a.drawCircle(18,73,4,p);
                a.restore();
            }
        };
    }
}
