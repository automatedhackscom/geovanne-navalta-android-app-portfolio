import com.geo.camerarecorder.ZoomMath;
public class ZoomMathTest {
    private static int n=0;
    static void check(float actual,float expected){n++;if(Math.abs(actual-expected)>0.0001f)throw new AssertionError(actual+" != "+expected);}
    public static void main(String[] args){
        check(ZoomMath.value(0,10000,2),1);check(ZoomMath.value(5000,10000,2),1.5f);
        check(ZoomMath.value(10000,10000,2),2);check(ZoomMath.value(15000,10000,2),1.5f);
        check(ZoomMath.value(20000,10000,2),1);check(ZoomMath.value(30000,10000,2),2);
        check(ZoomMath.value(100,0,2),1);check(ZoomMath.value(500,10000,1),1);
        check(ZoomMath.clamp(8,3),3);check(ZoomMath.clamp(0,3),1);check(ZoomMath.clamp(Float.NaN,3),1);
        check(ZoomMath.value(-10,10000,2),1);check(ZoomMath.value(25000,10000,2),1.5f);
        for(int i=0;i<20000;i+=137){float z=ZoomMath.value(i,10000,3);n++;if(z<1||z>3)throw new AssertionError(z);}
        System.out.println(n+" zoom assertions passed");
    }
}
