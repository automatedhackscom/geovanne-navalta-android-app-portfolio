package com.geonavalta.appshare;

import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.Build;
import android.provider.OpenableColumns;
import android.database.Cursor;
import java.io.*;
import java.util.*;
import java.util.zip.*;

final class AppArchive {
    static final class App {
        final String pkg,label,version; final long code, bytes;
        final boolean system; final ApplicationInfo info;
        App(PackageManager pm,PackageInfo p) {
            info=p.applicationInfo; pkg=p.packageName;
            label=String.valueOf(info.loadLabel(pm)); version=p.versionName==null?"?":p.versionName;
            code=Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;
            system=(info.flags&ApplicationInfo.FLAG_SYSTEM)!=0;
            long len=new File(info.sourceDir==null?"":info.sourceDir).length();
            if(info.splitSourceDirs!=null) for(String path:info.splitSourceDirs)len+=new File(path).length();
            bytes=len;
        }
        boolean split(){return info.splitSourceDirs!=null&&info.splitSourceDirs.length>0;}
    }
    static List<App> list(Context c) {
        PackageManager pm=c.getPackageManager();List<App> apps=new ArrayList<>();
        for(PackageInfo p:pm.getInstalledPackages(0)) {
            if(p.applicationInfo!=null && p.applicationInfo.sourceDir!=null)
                try{apps.add(new App(pm,p));}catch(Exception ignored){}
        }
        return apps;
    }
    static File vault(Context c)throws IOException{return FilesUtil.dir(c.getFilesDir(),"vault");}
    static File job(Context c)throws IOException{return FilesUtil.dir(vault(c),UUID.randomUUID().toString());}
    static File extract(App a,File job)throws IOException {
        String stem=FilesUtil.safe(a.pkg+"_"+a.code);
        if(stem.length()>145)stem=stem.substring(0,135)+"_"+Integer.toUnsignedString(a.pkg.hashCode(),16);
        File base=new File(a.info.sourceDir);
        if(!base.isFile()||!base.canRead())throw new IOException(a.label+": APK is not readable");
        if(!a.split()){
            File f=new File(job,stem+".apk");
            if(f.exists())throw new IOException("Duplicate output filename");
            try(InputStream in=new FileInputStream(base);OutputStream out=new FileOutputStream(f)){
                FilesUtil.copy(in,out,FilesUtil.MAX_BYTES);
            }catch(IOException e){f.delete();throw e;}
            return f;
        }
        ArrayList<File> files=new ArrayList<>();ArrayList<String> names=new ArrayList<>();
        files.add(base);names.add("base.apk");
        for(int i=0;i<a.info.splitSourceDirs.length;i++){
            File split=new File(a.info.splitSourceDirs[i]);
            if(!split.isFile()||!split.canRead())throw new IOException(a.label+": split unavailable");
            files.add(split);names.add("split_"+i+".apk");
        }
        File out=new File(job,stem+".gshare.zip");
        if(out.exists())throw new IOException("Duplicate output filename");
        FilesUtil.zip(out,files,names); return out;
    }
    static String displayName(Context c, Uri u){
        try(Cursor q=c.getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(q!=null&&q.moveToFirst())return q.getString(0);
        }catch(Exception ignored){}
        return "received.zip";
    }
    static List<File> importUri(Context c,Uri u)throws IOException {
        File job=job(c), source=new File(job,"import.part");
        try {
            try(InputStream in=c.getContentResolver().openInputStream(u);OutputStream out=new FileOutputStream(source)){
                if(in==null)throw new IOException("Cannot open file");
                FilesUtil.copy(in,out,FilesUtil.MAX_BYTES);
            }
            String name=FilesUtil.safe(displayName(c,u));
            // Android's parser recognizes standalone APKs regardless of original filename.
            File apk=new File(job,(name.endsWith(".apk")?name:"received.apk"));
            if(!source.renameTo(apk))throw new IOException("Cannot stage file");
            PackageInfo pi=c.getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(),0);
            if(pi!=null)return Collections.singletonList(apk);
            // Archive is either a split set or a batch ZIP. Inspect before copying.
            List<File> results=new ArrayList<>();boolean split=false;
            try(ZipFile z=new ZipFile(apk)){split=z.getEntry("base.apk")!=null;}
            if(split){
                File f=new File(job,name.endsWith(".gshare.zip")?name:"received.gshare.zip");
                if(!apk.renameTo(f))throw new IOException("Cannot name split archive");
                validateSplit(f);return Collections.singletonList(f);
            }
            long total=0;int count=0;
            try(ZipInputStream zin=new ZipInputStream(new BufferedInputStream(new FileInputStream(apk)))){
                ZipEntry e;
                while((e=zin.getNextEntry())!=null){
                    if(++count>FilesUtil.MAX_ENTRIES)throw new IOException("Too many archive entries");
                    String n=e.getName();
                    if(e.isDirectory()||!n.equals(FilesUtil.safe(n))||!FilesUtil.artifact(n))
                        throw new IOException("Unsupported bundle entry: "+n);
                    File dest=new File(job,n);
                    if(dest.exists())throw new IOException("Duplicate bundle file");
                    try(OutputStream out=new FileOutputStream(dest)){total+=FilesUtil.copy(zin,out,FilesUtil.MAX_BYTES-total);}
                    if(n.endsWith(".gshare.zip"))validateSplit(dest);
                    else if(c.getPackageManager().getPackageArchiveInfo(dest.getAbsolutePath(),0)==null)
                        throw new IOException("Invalid APK: "+n);
                    results.add(dest);
                }
            }
            if(results.isEmpty())throw new IOException("No supported apps in archive");
            apk.delete();return results;
        } catch(Exception e){FilesUtil.delete(job);throw new IOException("Import failed: "+e.getMessage(),e);}
    }
    static void validateSplit(File file)throws IOException {
        try(ZipFile z=new ZipFile(file)){
            if(z.getEntry("base.apk")==null)throw new IOException("Missing base.apk");
            int count=0;long total=0;Set<String> names=new HashSet<>();
            Enumeration<? extends ZipEntry> entries=z.entries();
            while(entries.hasMoreElements()){
                ZipEntry e=entries.nextElement();String n=e.getName();
                if(++count>FilesUtil.MAX_ENTRIES||e.isDirectory()||
                        !(n.equals("base.apk")||n.matches("split_[0-9]+\\.apk"))||
                        !names.add(n)||e.getSize()<0||e.getSize()>FilesUtil.MAX_BYTES-total)
                    throw new IOException("Invalid split entry");
                total+=e.getSize();
            }
        }
    }
    static List<File> all(Context c)throws IOException {
        List<File> a=new ArrayList<>();File[] jobs=vault(c).listFiles();
        if(jobs!=null)for(File j:jobs){File[] files=j.listFiles();if(files!=null)for(File f:files)
            if(f.isFile()&&FilesUtil.artifact(f.getName()))a.add(f);}
        a.sort((x,y)->Long.compare(y.lastModified(),x.lastModified()));
        return a;
    }
}
