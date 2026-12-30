package com.geo.camerarecorder;
public class ScreenSizeTest {
 public static void main(String[] args){int n=0;for(int w:new int[]{16,480,720,1080,1440,1920,2560})for(int h:new int[]{16,480,720,1080,1920,2400})for(int cap:new int[]{1280,1920}){int[] s=ScreenSize.fit(w,h,cap);if(s[0]<16||s[1]<16||s[0]%16!=0||s[1]%16!=0||Math.max(s[0],s[1])>cap||s[0]>w||s[1]>h)throw new AssertionError();n++;}System.out.println(n+" screen size cases passed");}
}
