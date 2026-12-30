package com.geo.hotspotmanager;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.*;
public class HotspotTile extends TileService{
    @Override public void onStartListening(){Tile t=getQsTile();if(t!=null){t.setLabel("Geo Hotspot");t.setState(HotspotService.current!=null&&HotspotService.current.reservation!=null?Tile.STATE_ACTIVE:Tile.STATE_INACTIVE);t.updateTile();}}
    @Override public void onClick(){
        Intent i=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if(Build.VERSION.SDK_INT>=34)startActivityAndCollapse(PendingIntent.getActivity(this,0,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        else startActivityAndCollapse(i);
    }
}
