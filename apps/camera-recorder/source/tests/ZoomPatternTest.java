import com.geo.camerarecorder.ZoomMath;
public class ZoomPatternTest {
 public static void main(String[] args){int count=0;for(int pattern=0;pattern<4;pattern++)for(long hold:new long[]{0,1000,5000}){long interval=10000;float min=1.5f,max=4f;for(long t=0;t<2*(interval+hold);t+=137){float z=ZoomMath.pattern(t,interval,min,max,pattern,hold);if(!Float.isFinite(z)||z<min-.0001f||z>max+.0001f)throw new AssertionError(z);count++;}for(long[] pair:new long[][]{{0,0},{interval,1},{interval+hold,1},{2*interval+hold,0},{2*(interval+hold),0}}){float z=ZoomMath.pattern(pair[0],interval,min,max,pattern,hold);if(Math.abs(z-(pair[1]==1?max:min))>.0001f)throw new AssertionError(z);count++;}}System.out.println(count+" zoom pattern assertions passed");}
}
