package com.geo.remotecontrol;
public final class ViewportTest {
    private static int checks;
    private static void eq(float a,float b){checks++;if(Math.abs(a-b)>.001f)throw new AssertionError("Expected "+b+", got "+a);}
    private static void ok(boolean condition){checks++;if(!condition)throw new AssertionError("Check "+checks);}
    public static void main(String[] args){
        Viewport.Rect r=Viewport.map(400,800,200,400,false,1,0,0);
        eq(r.left(),0);eq(r.top(),0);eq(r.x(200),.5f);eq(r.y(400),.5f);
        r=Viewport.map(1000,500,500,1000,false,1,0,0);
        eq(r.left(),375);eq(r.top(),0);eq(r.width(),250);eq(r.height(),500);
        ok(!r.contains(374,250));ok(r.contains(500,250));eq(r.x(500),.5f);
        r=Viewport.map(1000,500,500,1000,true,1,0,0);
        eq(r.left(),0);eq(r.top(),-750);eq(r.y(0),.375f);eq(r.y(250),.5f);
        r=Viewport.map(400,800,200,400,false,2,10000,-10000);
        eq(r.left(),0);eq(r.top(),-800);eq(r.x(200),.25f);eq(r.y(400),.75f);
        r=Viewport.map(400,800,200,400,false,9,0,0);eq(r.width(),1600);
        r=Viewport.map(400,800,200,400,false,Float.NaN,0,0);ok(!r.contains(0,0));
        r=Viewport.map(0,800,200,400,false,1,0,0);ok(!r.contains(0,0));
        System.out.println("PASS "+checks+" fit/fill/zoom/pan coordinate checks");
    }
}
