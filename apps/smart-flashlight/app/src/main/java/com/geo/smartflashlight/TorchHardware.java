package com.geo.smartflashlight;

import android.content.Context;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Build;
import android.os.Handler;

final class TorchHardware {
    interface Listener {void changed(boolean available,boolean on);}
    final CameraManager camera;
    String id;
    int maxStrength=1;
    boolean available=true,on=false,registered=false,owned=false;
    CameraManager.TorchCallback callback;
    TorchHardware(Context context){
        camera=(CameraManager)context.getSystemService(Context.CAMERA_SERVICE);
        if(camera==null)return;
        try{
            String fallback=null;
            for(String candidate:camera.getCameraIdList()){
                CameraCharacteristics cc=camera.getCameraCharacteristics(candidate);
                if(!Boolean.TRUE.equals(cc.get(CameraCharacteristics.FLASH_INFO_AVAILABLE)))continue;
                if(fallback==null)fallback=candidate;
                if(Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(cc.get(CameraCharacteristics.LENS_FACING))){
                    id=candidate;break;
                }
            }
            if(id==null)id=fallback;
            if(id!=null && Build.VERSION.SDK_INT>=33){
                Integer n=camera.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL);
                if(n!=null)maxStrength=Math.max(1,n);
            }
        }catch(CameraAccessException|RuntimeException ignored){id=null;}
    }
    void monitor(Handler handler,Listener listener){
        if(id==null)return;
        callback=new CameraManager.TorchCallback(){
            @Override public void onTorchModeUnavailable(String key){
                if(id.equals(key)){available=false;on=false;owned=false;listener.changed(false,false);}
            }
            @Override public void onTorchModeChanged(String key,boolean state){
                if(id.equals(key)){available=true;on=state;listener.changed(true,state);}
            }
        };
        camera.registerTorchCallback(callback,handler);registered=true;
    }
    boolean supports(){return id!=null;}
    void set(boolean value,int percent) throws CameraAccessException {
        if(id==null)throw new IllegalStateException("No flashlight detected");
        if(value){
            if(Build.VERSION.SDK_INT>=33 && maxStrength>1){
                int strength=Engine.clamp(Math.round((percent/100f)*maxStrength),1,maxStrength);
                camera.turnOnTorchWithStrengthLevel(id,strength);
            }else camera.setTorchMode(id,true);
            owned=true;on=true;
        }else if(owned){
            camera.setTorchMode(id,false);owned=false;on=false;
        }
    }
    boolean close(){
        boolean confirmed=true;
        try{set(false,100);}catch(Exception failure){confirmed=false;}
        if(registered){try{camera.unregisterTorchCallback(callback);}catch(RuntimeException ignored){}registered=false;}
        return confirmed;
    }
}
