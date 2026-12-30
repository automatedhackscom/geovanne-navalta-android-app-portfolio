package com.geonavalta.appshare;

import java.io.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;

final class FilesUtil {
    static final long MAX_BYTES = 4L * 1024 * 1024 * 1024;
    static final int MAX_ENTRIES = 256;
    static String safe(String s) {
        String name = s == null ? "app" : s.replaceAll("[^A-Za-z0-9._-]", "_");
        name = name.replaceAll("^\\.+", "");
        return name.isEmpty() ? "app" : name.substring(0, Math.min(180, name.length()));
    }
    static long copy(InputStream in, OutputStream out, long limit) throws IOException {
        byte[] b = new byte[64*1024]; long total=0; int n;
        while ((n=in.read(b))!=-1) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Cancelled");
            total+=n; if(total>limit) throw new IOException("File size limit exceeded");
            out.write(b,0,n);
        }
        return total;
    }
    static String sha(File file) throws IOException {
        try {
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            try(InputStream in=new BufferedInputStream(new FileInputStream(file))) {
                byte[] b=new byte[64*1024]; int n;
                while((n=in.read(b))!=-1) {
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Cancelled");
                    md.update(b,0,n);
                }
            }
            StringBuilder s=new StringBuilder();
            for(byte b:md.digest()) s.append(String.format(Locale.US,"%02x",b&255));
            return s.toString();
        } catch(NoSuchAlgorithmException e){throw new IOException(e);}
    }
    static File dir(File parent,String name)throws IOException {
        File d=new File(parent,name);
        if(!d.isDirectory()&&!d.mkdirs())throw new IOException("Cannot create folder");
        return d;
    }
    static void delete(File f) {
        if(f.isDirectory()){File[] a=f.listFiles();if(a!=null)for(File x:a)delete(x);}
        f.delete();
    }
    static void zip(File output, List<File> files, List<String> names)throws IOException {
        if(files.size()!=names.size()||files.size()>MAX_ENTRIES)throw new IOException("Too many files");
        long total=0;
        try(ZipOutputStream z=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(output)))) {
            z.setLevel(1);
            for(int i=0;i<files.size();i++) {
                z.putNextEntry(new ZipEntry(safe(names.get(i))));
                try(InputStream in=new FileInputStream(files.get(i))) {total+=copy(in,z,MAX_BYTES-total);}
                z.closeEntry();
            }
        }catch(IOException e){output.delete();throw e;}
    }
    static boolean artifact(String name) {
        return name.endsWith(".apk")||name.endsWith(".gshare.zip");
    }
    static boolean localIpv4(String ip) {
        String[] p=ip.split("\\.",-1);
        if(p.length!=4)return false;
        try {
            int[] a=new int[4];
            for(int i=0;i<4;i++) {
                if(!p[i].matches("0|[1-9][0-9]{0,2}"))return false;
                a[i]=Integer.parseInt(p[i]);if(a[i]>255)return false;
            }
            return a[0]==10||(a[0]==172&&a[1]>=16&&a[1]<=31)
                    ||(a[0]==192&&a[1]==168)||(a[0]==169&&a[1]==254);
        }catch(Exception ignored){return false;}
    }
    static String human(long n) {
        if(n>=1024L*1024*1024)return String.format(Locale.US,"%.2f GB",n/(1024.0*1024*1024));
        if(n>=1024L*1024)return String.format(Locale.US,"%.1f MB",n/(1024.0*1024));
        return String.format(Locale.US,"%.1f KB",n/1024.0);
    }
}
