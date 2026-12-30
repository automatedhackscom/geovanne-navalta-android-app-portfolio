package com.geonavalta.appshare;

import android.app.PendingIntent;
import android.content.*;
import android.content.pm.PackageInstaller;
import android.os.Build;
import java.io.*;
import java.util.*;
import java.util.zip.*;

final class InstallManager {
    static void install(Context c,File file)throws IOException{
        if(!c.getPackageManager().canRequestPackageInstalls())throw new IOException("Enable Install unknown apps first");
        PackageInstaller installer=c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        if(Build.VERSION.SDK_INT>=31)params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
        int id=installer.createSession(params);
        boolean committed=false;
        try(PackageInstaller.Session session=installer.openSession(id)){
            if(file.getName().endsWith(".apk")){
                try(InputStream in=new FileInputStream(file);OutputStream out=session.openWrite("base.apk",0,file.length())){
                    FilesUtil.copy(in,out,FilesUtil.MAX_BYTES);session.fsync(out);
                }
            }else{
                AppArchive.validateSplit(file);long bytes=0;
                try(ZipFile z=new ZipFile(file)){
                    List<? extends ZipEntry> entries=Collections.list(z.entries());
                    entries.sort((a,b)->Boolean.compare(!a.getName().equals("base.apk"),!b.getName().equals("base.apk")));
                    for(ZipEntry e:entries){
                        try(InputStream in=z.getInputStream(e);OutputStream out=session.openWrite(e.getName(),0,e.getSize())){
                            bytes+=FilesUtil.copy(in,out,FilesUtil.MAX_BYTES-bytes);session.fsync(out);
                        }
                    }
                }
            }
            Intent result=new Intent(c,InstallReceiver.class).setAction("com.geonavalta.appshare.INSTALL_RESULT");
            int flags=PendingIntent.FLAG_UPDATE_CURRENT;
            if(Build.VERSION.SDK_INT>=31)flags|=PendingIntent.FLAG_MUTABLE;
            session.commit(PendingIntent.getBroadcast(c,id,result,flags).getIntentSender());
            committed=true;
        }finally{if(!committed)try{installer.abandonSession(id);}catch(Exception ignored){}}
    }
}
