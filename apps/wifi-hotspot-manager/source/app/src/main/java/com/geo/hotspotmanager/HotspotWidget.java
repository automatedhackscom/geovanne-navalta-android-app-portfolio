package com.geo.hotspotmanager;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;
public class HotspotWidget extends AppWidgetProvider{
    @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){for(int id:ids){RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.widget);v.setOnClickPendingIntent(R.id.widget_title,HotspotService.open(c));v.setOnClickPendingIntent(R.id.widget_action,HotspotService.open(c));m.updateAppWidget(id,v);}}
}
