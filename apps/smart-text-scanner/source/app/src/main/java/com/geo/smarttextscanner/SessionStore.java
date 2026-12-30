package com.geo.smarttextscanner;

import android.content.Context;import android.util.AtomicFile;
import java.io.*;import java.nio.charset.StandardCharsets;import java.util.*;
import java.util.zip.*;

/** Retains v1.0.0 session filenames in filesDir, adding independent folders and snapshots. */
final class SessionStore {
    private final File root,backups,folders;
    SessionStore(Context c){root=c.getFilesDir();backups=new File(root,"backups");folders=new File(root,"session_folders");backups.mkdirs();folders.mkdirs();}
    static boolean valid(String name){return name!=null&&name.matches("GeoScan_[a-zA-Z0-9_-]+\\.txt");}
    private File file(String name){if(!valid(name))throw new IllegalArgumentException("Invalid session name");return new File(root,name);}
    private static String read(File f)throws IOException{return new String(new AtomicFile(f).readFully(),StandardCharsets.UTF_8);}
    private static void write(File f,String s)throws IOException{
        AtomicFile a=new AtomicFile(f);FileOutputStream out=null;try{out=a.startWrite();out.write(s.getBytes(StandardCharsets.UTF_8));a.finishWrite(out);}catch(IOException e){if(out!=null)a.failWrite(out);throw e;}
    }
    String load(String name)throws IOException{return read(file(name));}
    void save(String name,String text,boolean backup)throws IOException{
        File f=file(name),snap=new File(backups,name);
        String previous=null;
        if(backup&&(!snap.exists()||System.currentTimeMillis()-snap.lastModified()>60000)){
            try{previous=read(f);}catch(FileNotFoundException ignored){}
        }
        write(f,text);
        if(backup&&(!snap.exists()||previous!=null)){
            String snapshot=previous==null||previous.isEmpty()?text:previous;
            if(!snapshot.isEmpty())write(snap,snapshot);
        }
    }
    String folder(String name){try{return read(new File(folders,file(name).getName()));}catch(IOException e){return "";}}
    void folder(String name,String folder)throws IOException{write(new File(folders,file(name).getName()),ScanLogic.safeFolder(folder));}
    String backup(String name)throws IOException{return read(new File(backups,file(name).getName()));}
    List<String> list(){
        Set<String> names=new HashSet<>();
        File[] fs=root.listFiles();if(fs!=null)for(File f:fs){String n=f.getName();if(n.endsWith(".bak"))n=n.substring(0,n.length()-4);if(valid(n))names.add(n);}
        List<String> l=new ArrayList<>(names);l.sort(Collections.reverseOrder());return l;
    }
    void delete(String name){new AtomicFile(file(name)).delete();new AtomicFile(new File(folders,name)).delete();new AtomicFile(new File(backups,name)).delete();}
    void exportBackup(OutputStream out)throws IOException{
        try(ZipOutputStream z=new ZipOutputStream(out)){
            for(String n:list()){
                add(z,"sessions/"+n,load(n));add(z,"folders/"+n,folder(n));
                try{add(z,"snapshots/"+n,backup(n));}catch(FileNotFoundException ignored){}
            }
        }
    }
    private static void add(ZipOutputStream z,String n,String s)throws IOException{z.putNextEntry(new ZipEntry(n));z.write(s.getBytes(StandardCharsets.UTF_8));z.closeEntry();}
}
