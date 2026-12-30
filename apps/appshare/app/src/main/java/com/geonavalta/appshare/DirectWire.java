package com.geonavalta.appshare;

import java.io.*;
import java.security.*;
import java.util.*;
import java.util.regex.*;

/** Bounded binary protocol for direct, consent-based package streaming. */
final class DirectWire {
    static final String MAGIC="GAS2";
    static final int CATALOG=1, STREAM=2, DONE=0x47415332;
    static final int MAX_APPS=100, MAX_PARTS=256;
    static final class Pair {
        final String ip, token, fingerprint; final int port;
        Pair(String ip,int port,String token,String fingerprint){
            this.ip=ip;this.port=port;this.token=token;this.fingerprint=fingerprint;
        }
        String code(){return "geoappshare://pair/"+ip+":"+port+"/"+token+"/"+fingerprint;}
        static Pair parse(String raw)throws IOException{
            Matcher m=Pattern.compile("geoappshare://pair/([0-9.]+):([0-9]{1,5})/([0-9a-f]{32})/([0-9a-f]{64})").matcher(raw.trim());
            if(!m.matches()||!FilesUtil.localIpv4(m.group(1)))throw new IOException("Invalid direct pairing code");
            int port=Integer.parseInt(m.group(2));
            if(port<1||port>65535)throw new IOException("Invalid pairing port");
            return new Pair(m.group(1),port,m.group(3),m.group(4));
        }
    }
    static final class Part {
        final long size; final String sha;
        Part(long size,String sha)throws IOException{
            if(size<=0||size>FilesUtil.MAX_BYTES||!sha.matches("[0-9a-f]{64}"))throw new IOException("Invalid package part");
            this.size=size;this.sha=sha;
        }
    }
    static final class Item {
        final String pkg,label,version;final long total;final List<Part> parts;
        Item(String pkg,String label,String version,List<Part> parts)throws IOException{
            if(!pkg.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)*")||pkg.length()>255||
               label.isEmpty()||label.length()>256||version.length()>128||
               parts.isEmpty()||parts.size()>MAX_PARTS)throw new IOException("Invalid package catalog");
            this.pkg=pkg;this.label=label;this.version=version;this.parts=Collections.unmodifiableList(new ArrayList<>(parts));
            long n=0;for(Part p:parts){if(p.size>FilesUtil.MAX_BYTES-n)throw new IOException("App exceeds 4 GiB");n+=p.size;}total=n;
        }
        String summary(){return label+" • "+version+"\n"+pkg+" • "+FilesUtil.human(total)+" • "+parts.size()+" package part(s)";}
        void write(DataOutputStream out)throws IOException{
            out.writeUTF(pkg);out.writeUTF(label);out.writeUTF(version);out.writeInt(parts.size());
            for(Part p:parts){out.writeLong(p.size);out.writeUTF(p.sha);}
        }
        static Item read(DataInputStream in)throws IOException{
            String pkg=in.readUTF(),label=in.readUTF(),ver=in.readUTF();int count=in.readInt();
            if(count<1||count>MAX_PARTS)throw new IOException("Invalid number of package parts");
            List<Part> parts=new ArrayList<>();
            for(int i=0;i<count;i++)parts.add(new Part(in.readLong(),in.readUTF()));
            return new Item(pkg,label,ver,parts);
        }
        boolean same(Item other){
            if(!pkg.equals(other.pkg)||!label.equals(other.label)||!version.equals(other.version)||parts.size()!=other.parts.size())return false;
            for(int i=0;i<parts.size();i++){Part a=parts.get(i),b=other.parts.get(i);if(a.size!=b.size||!a.sha.equals(b.sha))return false;}
            return true;
        }
    }
    static String hex(byte[] bytes){
        StringBuilder b=new StringBuilder();for(byte x:bytes)b.append(String.format(Locale.US,"%02x",x&255));return b.toString();
    }
    static MessageDigest digest()throws IOException{
        try{return MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new IOException(e);}
    }
    static boolean equal(String a,String b){
        return MessageDigest.isEqual(a.getBytes(java.nio.charset.StandardCharsets.UTF_8),b.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    interface Count {void update(long n)throws IOException;}
    /** Copy exactly one bounded part, leaving the next protocol field unread. */
    static void copyPart(InputStream in,OutputStream out,Part part,Count count)throws IOException{
        byte[] buf=new byte[65536];long remaining=part.size;MessageDigest md=digest();
        while(remaining>0){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Cancelled");
            int n=in.read(buf,0,(int)Math.min(remaining,buf.length));
            if(n<0)throw new EOFException("Incomplete package stream");
            if(n==0)continue;
            md.update(buf,0,n);out.write(buf,0,n);remaining-=n;count.update(part.size-remaining);
        }
        if(!equal(hex(md.digest()),part.sha))throw new IOException("Package checksum mismatch");
    }
}
