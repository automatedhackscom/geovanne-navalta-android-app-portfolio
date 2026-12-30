package com.geo.camerarecorder;
/** Keep the initial display aspect ratio, cap the long edge and align for AVC encoders. */
final class ScreenSize {
    static int[] fit(int width,int height,int limit){
        width=Math.max(16,width);height=Math.max(16,height);limit=Math.max(16,limit);
        double scale=Math.min(1.0,limit/(double)Math.max(width,height));
        return new int[]{Math.max(16,(int)(width*scale)/16*16),Math.max(16,(int)(height*scale)/16*16)};
    }
}
