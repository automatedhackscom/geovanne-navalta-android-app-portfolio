package com.geo.remotecontrol;

import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.*;
import java.nio.charset.StandardCharsets;

/** Length-prefixed, bounded protocol. All packets ride inside a pinned TLS socket. */
final class Protocol {
    static final int HELLO=1, WAIT=2, ACCEPT=3, REJECT=4, FRAME=5, STATS=6, END=7,
            PING=8, QUALITY=11, HINT=13, HINT_ACK=14, INPUT=15, NAV=16, INPUT_ACK=17, CONTROL_STATUS=18, DOUBLE_TAP=19, APP_LIST=20, APP_SWITCH=21, TEXT_INPUT=22, TEXT_STATUS=23, SESSION_STATE=24;
    static final int VIEW=0, GUIDE=1, CONTROL=2;
    static final long INVITATION_MS=500_000L;
    static final long FRAME_FRESH_MS=4000L;
    static final int INPUT_PAUSED=0, INPUT_OK=1, INPUT_SCOPE=2, INPUT_STALE=3,
            INPUT_BUSY=4, INPUT_SERVICE=5, INPUT_SCREEN=6, INPUT_CANCELLED=7, INPUT_INVALID=8, INPUT_TEXT_UNAVAILABLE=9;
    static final int MAX_APPS=24,MAX_TEXT_BYTES=512;
    static final int SESSION_ACTIVE=1,SESSION_PAUSED=2;
    static final int MAX_PACKET=2_000_000;
    static final int PORT_MIN=1024;
    static final SecureRandom RNG = new SecureRandom();
    record Packet(int type, byte[] bytes) {}
    record Pairing(String ip, int port, String fingerprint, String token) {
        String encode() { return "GRC7|"+ip+"|"+port+"|"+fingerprint+"|"+token; }
        static Pairing parse(String value) {
            if(value==null||value.length()>160)throw new IllegalArgumentException("Invalid pairing QR.");
            String[] p=value.trim().split("\\|",-1);
            if(p.length!=5||!p[0].equals("GRC7")||!allowedIp(p[1])||!p[2].matches("[0-9]{1,5}")
                    ||!p[3].matches("[a-fA-F0-9]{64}")||!p[4].matches("[a-fA-F0-9]{32}"))
                throw new IllegalArgumentException("Invalid pairing QR. Scan a fresh GRC7 QR from the host.");
            int port=Integer.parseInt(p[2]);
            if(port<PORT_MIN||port>65535) throw new IllegalArgumentException("Invalid port.");
            return new Pairing(p[1],port,p[3].toLowerCase(Locale.ROOT),p[4].toLowerCase(Locale.ROOT));
        }
    }
    static boolean allowedIp(String ip) {
        if(ip==null||!ip.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) return false;
        String[] s=ip.split("\\.");
        int[] a=new int[4];
        for(int i=0;i<4;i++){
            a[i]=Integer.parseInt(s[i]);
            if(a[i]>255||!Integer.toString(a[i]).equals(s[i])) return false;
        }
        return a[0]==10 || (a[0]==172&&a[1]>=16&&a[1]<=31)
            || (a[0]==192&&a[1]==168) || (a[0]==100&&a[1]>=64&&a[1]<=127);
    }
    static List<String> addresses() throws SocketException {
        ArrayList<String> list=new ArrayList<>();
        Enumeration<NetworkInterface> all=NetworkInterface.getNetworkInterfaces();
        if(all==null) return list;
        while(all.hasMoreElements()){
            NetworkInterface n=all.nextElement();
            if(!n.isUp()||n.isLoopback())continue;
            Enumeration<InetAddress> ips=n.getInetAddresses();
            while(ips.hasMoreElements()){
                String ip=ips.nextElement().getHostAddress();
                if(allowedIp(ip)&&!list.contains(ip)) list.add(ip);
            }
        }
        Collections.sort(list);
        return list;
    }
    static String hex(byte[] data){
        final char[] digits="0123456789abcdef".toCharArray();
        char[] result=new char[data.length*2];
        for(int i=0;i<data.length;i++){int x=data[i]&255;result[i*2]=digits[x>>>4];result[i*2+1]=digits[x&15];}
        return new String(result);
    }
    static String randomToken(){byte[] b=new byte[16];RNG.nextBytes(b);return hex(b);}
    static String fingerprint(byte[] cert) throws Exception{return hex(MessageDigest.getInstance("SHA-256").digest(cert));}
    static boolean same(String a,String b){return a!=null&&b!=null&&MessageDigest.isEqual(a.getBytes(StandardCharsets.US_ASCII),b.getBytes(StandardCharsets.US_ASCII));}
    static void write(DataOutputStream out,int type,byte[] data)throws IOException{
        if(!validLength(type,data.length)||!validPayload(type,data))throw new IOException("Invalid packet");
        synchronized(out){out.writeInt(data.length+1);out.writeByte(type);out.write(data);out.flush();}
    }
    static Packet read(DataInputStream in)throws IOException {
        int size=in.readInt();if(size<1||size>MAX_PACKET+1)throw new IOException("Invalid packet length");
        int type=in.readUnsignedByte();if(!validLength(type,size-1))throw new IOException("Invalid packet type or length");
        byte[] b=new byte[size-1];in.readFully(b);
        if(!validPayload(type,b))throw new IOException("Invalid packet payload");
        return new Packet(type,b);
    }
    static byte[] text(String s){return s.getBytes(StandardCharsets.UTF_8);}
    static String str(byte[] s){return new String(s,StandardCharsets.UTF_8);}
    static boolean knownType(int type){
        // Legacy commands remain invalid; GRC7 uses separately validated input packets.
        return (type>=HELLO&&type<=PING)||type==QUALITY||type==HINT||type==HINT_ACK||type==INPUT||type==NAV||type==INPUT_ACK||type==CONTROL_STATUS||type==DOUBLE_TAP||type==APP_LIST||type==APP_SWITCH||type==TEXT_INPUT||type==TEXT_STATUS||type==SESSION_STATE;
    }
    static boolean validLength(int type,int n){
        if(!knownType(type)||n<0||n>MAX_PACKET)return false;
        return switch(type){
            case HELLO -> n==32;
            case WAIT,END,PING -> n==0;
            case ACCEPT,QUALITY,HINT,HINT_ACK,INPUT_ACK -> n==1;
            case NAV,CONTROL_STATUS,APP_SWITCH,TEXT_STATUS -> n==5;
            case SESSION_STATE -> n==9;
            case TEXT_INPUT -> n>=5&&n<=5+MAX_TEXT_BYTES;
            case APP_LIST -> n>=1&&n<=8192;
            case INPUT,DOUBLE_TAP -> n==24;
            case REJECT -> n<=256;
            case STATS -> n<=512;
            case FRAME -> n>12;
            default -> false;
        };
    }
    record Gesture(float x1,float y1,float x2,float y2,int millis){
        boolean valid(){
            // Interior only: do not expose notification/control bar or system edge gestures.
            return coordinate(x1,y1)&&coordinate(x2,y2)&&millis>=70&&millis<=1000;
        }
        boolean stationary(){return Math.abs(x1-x2)+Math.abs(y1-y2)<0.001f;}
        private static boolean coordinate(float x,float y){
            return Float.isFinite(x)&&Float.isFinite(y)&&x>=0.06f&&x<=0.94f&&y>=0.10f&&y<=0.90f;
        }
        byte[] encode(){
            return java.nio.ByteBuffer.allocate(20).putFloat(x1).putFloat(y1).putFloat(x2).putFloat(y2).putInt(millis).array();
        }
        static Gesture decode(byte[] bytes){
            if(bytes==null||bytes.length!=20)return null;
            java.nio.ByteBuffer b=java.nio.ByteBuffer.wrap(bytes);
            Gesture g=new Gesture(b.getFloat(),b.getFloat(),b.getFloat(),b.getFloat(),b.getInt());
            return g.valid()?g:null;
        }
    }
    static boolean validPayload(int type,byte[] b){
        return switch(type){
            case HINT,HINT_ACK -> validatedHint(b)>=0;
            case INPUT -> inputEpoch(b)>0&&inputGesture(b)!=null;
            case DOUBLE_TAP -> { Gesture g=inputGesture(b); yield inputEpoch(b)>0&&g!=null&&g.stationary()&&g.millis()==70; }
            case NAV -> b.length==5&&inputEpoch(b)>0&&(b[4]==1||b[4]==2);
            case ACCEPT,QUALITY -> b.length==1&&b[0]>=0&&b[0]<=2;
            case INPUT_ACK -> b.length==1&&b[0]>=INPUT_PAUSED&&b[0]<=INPUT_TEXT_UNAVAILABLE;
            case CONTROL_STATUS -> b.length==5&&inputEpoch(b)>0&&b[4]>=INPUT_PAUSED&&b[4]<=INPUT_TEXT_UNAVAILABLE;
            case FRAME -> b.length>12&&inputEpoch(b)>0;
            case APP_SWITCH -> b.length==5&&inputEpoch(b)>0&&(b[4]&255)<MAX_APPS;
            case TEXT_INPUT -> inputEpoch(b)>0&&validTextBody(b);
            case TEXT_STATUS -> b.length==5&&inputEpoch(b)>0&&b[4]>=INPUT_PAUSED&&b[4]<=INPUT_TEXT_UNAVAILABLE;
            case APP_LIST -> decodeApps(b)!=null;
            case SESSION_STATE -> b.length==9&&(b[0]==SESSION_ACTIVE||b[0]==SESSION_PAUSED)
                    &&sessionSeconds(b)>=0&&sessionSeconds(b)<=SessionWindow.MAX/1000;
            default -> true;
        };
    }
    // Revision binds each input to the exact locally approved foreground scope.
    static byte[] epochPayload(int epoch,byte[] body){
        return java.nio.ByteBuffer.allocate(4+body.length).putInt(epoch).put(body).array();
    }
    static int inputEpoch(byte[] data){return data==null||data.length<4?0:java.nio.ByteBuffer.wrap(data).getInt();}
    static Gesture inputGesture(byte[] data){
        return data==null||data.length!=24?null:Gesture.decode(Arrays.copyOfRange(data,4,24));
    }
    // The remote chooser receives only host-selected display names, not an installed-app inventory.
    static byte[] appList(String[] names)throws IOException{
        if(names.length>MAX_APPS)throw new IOException("Too many apps");
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(buf);out.writeByte(names.length);
        for(String name:names){if(!safeLabel(name))throw new IOException("Invalid app label");out.writeUTF(name);}
        byte[] result=buf.toByteArray();
        if(result.length>8192)throw new IOException("App list too long");
        return result;
    }
    static String[] decodeApps(byte[] data){
        if(data==null||data.length<1||data.length>8192)return null;
        try{
            DataInputStream in=new DataInputStream(new ByteArrayInputStream(data));
            int count=in.readUnsignedByte();if(count>MAX_APPS)return null;
            String[] names=new String[count];
            for(int i=0;i<count;i++){names[i]=in.readUTF();if(!safeLabel(names[i]))return null;}
            return in.available()==0?names:null;
        }catch(IOException e){return null;}
    }
    static boolean safeLabel(String s){
        if(s==null||s.trim().isEmpty()||s.length()>80)return false;
        return s.codePoints().noneMatch(c->Character.isISOControl(c)||Character.getType(c)==Character.FORMAT);
    }
    static boolean validTextBody(byte[] b){
        if(b==null||b.length<5||b.length>5+MAX_TEXT_BYTES)return false;
        int op=b[4]&255;
        if(op==1||op==2)return b.length==5; // explicit backspace/delete only
        if(op!=0||b.length==5)return false;
        String text=decodeText(b);
        return text!=null&&!text.isEmpty()&&text.codePoints().noneMatch(c->Character.isISOControl(c)&&c!='\n');
    }
    static String decodeText(byte[] b){
        if(b==null||b.length<5)return null;
        try{return StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                .decode(java.nio.ByteBuffer.wrap(b,5,b.length-5)).toString();}
        catch(java.nio.charset.CharacterCodingException e){return null;}
    }
    static byte[] textInput(int epoch,String text){
        byte[] raw=text(text);byte[] body=new byte[raw.length+1];
        System.arraycopy(raw,0,body,1,raw.length);return epochPayload(epoch,body);
    }
    static byte[] sessionState(boolean paused,long seconds){return java.nio.ByteBuffer.allocate(9).put((byte)(paused?SESSION_PAUSED:SESSION_ACTIVE)).putLong(seconds).array();}
    static long sessionSeconds(byte[] b){return b!=null&&b.length==9?java.nio.ByteBuffer.wrap(b,1,8).getLong():-1;}
    static String inputMessage(int code){
        return switch(code){
            case INPUT_OK -> "Ready";
            case INPUT_SCOPE -> "Paused: host must open the approved app.";
            case INPUT_STALE -> "Paused: waiting for a fresh visible host frame.";
            case INPUT_BUSY -> "One gesture is still processing. Try again.";
            case INPUT_SERVICE -> "Paused: host Accessibility unavailable.";
            case INPUT_SCREEN -> "Paused: screen, permission or connection is unavailable.";
            case INPUT_CANCELLED -> "Gesture cancelled or rejected by Android.";
            case INPUT_INVALID -> "Input outside the permitted area or invalid text.";
            case INPUT_TEXT_UNAVAILABLE -> "Text input requires an approved, focused ordinary text field and host authorization.";
            default -> "Remote input is paused.";
        };
    }
    static boolean vpnRange(String ip){return allowedIp(ip)&&ip.startsWith("100.");}
    static String hintMessage(int id){
        return switch(id){
            case 1 -> "Please go back.";
            case 2 -> "Please go to your Home screen.";
            case 3 -> "Please scroll up.";
            case 4 -> "Please scroll down.";
            case 5 -> "Please pause here.";
            case 6 -> "Please open or switch the approved app using Geo on your phone.";
            case 7 -> "Please use your Recent Apps screen to choose the next app.";
            default -> null;
        };
    }
    static int validatedHint(byte[] payload){
        if(payload==null||payload.length!=1)return -1;
        int id=payload[0]&255;
        return hintMessage(id)==null?-1:id;
    }
    static byte[] frame(int w,int h,byte[] jpeg,int epoch)throws IOException{
        if(epoch<=0||w<1||h<1||w>1920||h>1920||jpeg.length<1||jpeg.length>MAX_PACKET-12)throw new IOException("Bad frame");
        ByteArrayOutputStream b=new ByteArrayOutputStream(jpeg.length+12);
        DataOutputStream d=new DataOutputStream(b);d.writeInt(epoch);d.writeInt(w);d.writeInt(h);d.write(jpeg);return b.toByteArray();
    }
}
