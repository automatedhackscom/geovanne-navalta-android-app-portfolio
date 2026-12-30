package com.geo.camerarecorder;

import android.content.*;
import android.media.*;
import android.os.Build;
import android.hardware.camera2.*;
import android.util.Size;
import android.util.Range;

/** Persisted settings; old HD and microphone choices remain the default. */
final class ProSettings {
    final int edge,fps,bitrate,audioRate,segment,pattern,hold,orientation,screenAudio,faceSize;
    final String keyframes;final boolean circular;
    final boolean hevc,facecam,toolbar,protect,stabilize,torch,night;
    final int exposure,wb,iso;
    final float minZoom,manualZoom,micGain,playGain;
    ProSettings(Context c){
        SharedPreferences p=c.getSharedPreferences("pro",0);
        edge=p.getInt("edge",0);fps=p.getInt("fps",30);bitrate=p.getInt("bitrate",0);audioRate=p.getInt("audioRate",128);segment=p.getInt("segment",0);pattern=p.getInt("pattern",0);hold=p.getInt("hold",0);orientation=p.getInt("orientation",0);screenAudio=p.getInt("screenAudio",0);faceSize=p.getInt("faceSize",120);
        keyframes=p.getString("keyframes","0:1,50:2,100:1");circular=p.getBoolean("circular",false);
        hevc=p.getBoolean("hevc",false);facecam=p.getBoolean("facecam",false);toolbar=p.getBoolean("toolbar",false);protect=p.getBoolean("protect",true);stabilize=p.getBoolean("stabilize",false);torch=p.getBoolean("torch",false);night=p.getBoolean("night",false);
        exposure=p.getInt("exposure",0);wb=p.getInt("wb",0);iso=p.getInt("iso",0);minZoom=p.getFloat("minZoom",1);manualZoom=p.getFloat("manualZoom",1);micGain=p.getFloat("micGain",1);playGain=p.getFloat("playGain",1);
    }
    int edge(boolean hd){return edge==0?(hd?1920:1280):edge;}
    int bitrate(int width,boolean screen){return bitrate==0?(width>=1920?(screen?8:10):width>=1280?(screen?4:5):2)*1_000_000:bitrate*1_000_000;}
    int codec(Size size,int fps){return hevc && supports("video/hevc",size,fps)?MediaRecorder.VideoEncoder.HEVC:MediaRecorder.VideoEncoder.H264;}
    static boolean supports(String mime,Size size,int fps){try{for(MediaCodecInfo i:new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()){if(!i.isEncoder())continue;for(String t:i.getSupportedTypes())if(t.equalsIgnoreCase(mime)&&i.getCapabilitiesForType(t).getVideoCapabilities().areSizeAndRateSupported(size.getWidth(),size.getHeight(),fps))return true;}}catch(Exception ignored){}return false;}
    static boolean has(int[] arr,int n){if(arr!=null)for(int a:arr)if(a==n)return true;return false;}
    void controls(CaptureRequest.Builder r,CameraCharacteristics c,boolean front){
        int[] af=c.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES);if(has(af,CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO))r.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO);
        Range<Integer> exp=c.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);if(exp!=null)r.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,exp.clamp(exposure));
        if(has(c.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES),wb)&&wb!=0)r.set(CaptureRequest.CONTROL_AWB_MODE,wb);
        if(stabilize&&has(c.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES),1))r.set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,1);
        if(!front&&Boolean.TRUE.equals(c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE)))r.set(CaptureRequest.FLASH_MODE,torch?CaptureRequest.FLASH_MODE_TORCH:CaptureRequest.FLASH_MODE_OFF);
        if(night&&has(c.get(CameraCharacteristics.CONTROL_AVAILABLE_SCENE_MODES),CaptureRequest.CONTROL_SCENE_MODE_NIGHT)){r.set(CaptureRequest.CONTROL_MODE,CaptureRequest.CONTROL_MODE_USE_SCENE_MODE);r.set(CaptureRequest.CONTROL_SCENE_MODE,CaptureRequest.CONTROL_SCENE_MODE_NIGHT);}
        Range<Integer> sensitivity=c.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);Range<Long> time=c.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);
        if(iso>0&&sensitivity!=null&&time!=null&&has(c.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES),0)){r.set(CaptureRequest.CONTROL_MODE,CaptureRequest.CONTROL_MODE_AUTO);r.set(CaptureRequest.CONTROL_AE_MODE,CaptureRequest.CONTROL_AE_MODE_OFF);r.set(CaptureRequest.SENSOR_SENSITIVITY,sensitivity.clamp(iso));r.set(CaptureRequest.SENSOR_EXPOSURE_TIME,time.clamp(10_000_000L));}
    }
}
