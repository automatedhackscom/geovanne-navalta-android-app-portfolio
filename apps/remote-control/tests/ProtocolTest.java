package com.geo.remotecontrol;
import java.io.*;
import java.util.Arrays;

public class ProtocolTest {
    static int checks=0;
    static void ok(boolean value){checks++;if(!value)throw new AssertionError("Check "+checks);}
    interface Checked {void run()throws Exception;}
    static void rejects(Checked c)throws Exception{checks++;try{c.run();}catch(IllegalArgumentException|IOException expected){return;}throw new AssertionError("Expected rejection "+checks);}
    public static void main(String[] args)throws Exception{
        String token=Protocol.randomToken(),pin="ab".repeat(32);
        ok(token.length()==32);ok(!token.equals(Protocol.randomToken()));
        Protocol.Pairing p=new Protocol.Pairing("192.168.1.25",35000,pin,token);
        ok(Protocol.Pairing.parse(p.encode()).equals(p));
        for(String ip:new String[]{"10.0.0.1","172.16.0.1","172.31.255.254","192.168.1.29","100.64.0.1","100.127.1.1"})ok(Protocol.allowedIp(ip));
        for(String ip:new String[]{"8.8.8.8","127.0.0.1","0.0.0.0","172.32.1.1","100.128.1.1","192.168.1.256","192.168.01.1","example.com","::1","1.2.3","192.168.1.2:5"})ok(!Protocol.allowedIp(ip));
        rejects(()->Protocol.Pairing.parse("GRC7|8.8.8.8|35000|"+pin+"|"+token));
        rejects(()->Protocol.Pairing.parse("GRC7|10.0.0.1|65536|"+pin+"|"+token));
        rejects(()->Protocol.Pairing.parse("GRC7|10.0.0.1|80|"+pin+"|"+token));
        rejects(()->Protocol.Pairing.parse("GRC7|10.0.0.1|35000|"+pin+"|x"));
        rejects(()->Protocol.Pairing.parse("GRC7|10.0.0.1|35000|x|"+token));
        rejects(()->Protocol.Pairing.parse(p.encode()+"|junk"));
        ok(Protocol.same(token,token));ok(!Protocol.same(token,Protocol.randomToken()));ok(!Protocol.same(null,token));
        ByteArrayOutputStream out=new ByteArrayOutputStream();DataOutputStream data=new DataOutputStream(out);
        Protocol.write(data,Protocol.HELLO,Protocol.text(token));
        Protocol.write(data,Protocol.PING,new byte[0]);
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(out.toByteArray()));
        Protocol.Packet packet=Protocol.read(in);ok(packet.type()==Protocol.HELLO);ok(Protocol.str(packet.bytes()).equals(token));
        packet=Protocol.read(in);ok(packet.type()==Protocol.PING&&packet.bytes().length==0);
        rejects(()->Protocol.read(in));
        rejects(()->Protocol.write(data,0,new byte[0]));
        rejects(()->Protocol.write(data,1,new byte[Protocol.MAX_PACKET+1]));
        rejects(()->Protocol.read(new DataInputStream(new ByteArrayInputStream(new byte[]{0,0,0,0}))));
        rejects(()->Protocol.read(new DataInputStream(new ByteArrayInputStream(new byte[]{0x7f,0x7f,0x7f,0x7f}))));
        rejects(()->Protocol.read(new DataInputStream(new ByteArrayInputStream(new byte[]{0,0,0,1,99}))));
        rejects(()->Protocol.Pairing.parse(p.encode().replace("GRC7","GRC1")));
        rejects(()->Protocol.Pairing.parse(p.encode().replace("GRC7","GRC2")));
        rejects(()->Protocol.Pairing.parse(p.encode().replace("GRC7","GRC3")));
        rejects(()->Protocol.Pairing.parse(p.encode().replace("GRC7","GRC4")));
        rejects(()->Protocol.Pairing.parse(p.encode().replace("GRC7","GRC5")));
        rejects(()->Protocol.Pairing.parse(p.encode().replace("GRC7","GRC6")));
        rejects(()->Protocol.Pairing.parse(null));
        rejects(()->Protocol.Pairing.parse("x".repeat(161)));
        rejects(()->Protocol.Pairing.parse("https://example.com/"));
        ok(Protocol.Pairing.parse(p.encode()).encode().equals(p.encode()));
        ok(Protocol.vpnRange("100.64.0.1"));ok(!Protocol.vpnRange("192.168.1.2"));ok(!Protocol.vpnRange("100.128.1.2"));
        Protocol.Gesture g=new Protocol.Gesture(.3f,.4f,.6f,.7f,250);
        ok(g.valid());ok(Protocol.Gesture.decode(g.encode()).equals(g));
        ByteArrayOutputStream inputWire=new ByteArrayOutputStream();
        Protocol.write(new DataOutputStream(inputWire),Protocol.INPUT,Protocol.epochPayload(7,g.encode()));
        Protocol.Packet input=Protocol.read(new DataInputStream(new ByteArrayInputStream(inputWire.toByteArray())));
        ok(input.type()==Protocol.INPUT&&Protocol.inputEpoch(input.bytes())==7&&Protocol.inputGesture(input.bytes()).equals(g));
        for(Protocol.Gesture invalid:new Protocol.Gesture[]{
            new Protocol.Gesture(Float.NaN,.5f,.5f,.5f,100),new Protocol.Gesture(.5f,.5f,Float.POSITIVE_INFINITY,.5f,100),
            new Protocol.Gesture(0,.5f,.5f,.5f,100),new Protocol.Gesture(.5f,.02f,.5f,.5f,100),
            new Protocol.Gesture(.5f,.5f,.95f,.5f,100),new Protocol.Gesture(.5f,.5f,.5f,.91f,100),
            new Protocol.Gesture(.5f,.5f,.5f,.5f,0),new Protocol.Gesture(.5f,.5f,.5f,.5f,1001)}){
            ok(!invalid.valid());ok(Protocol.Gesture.decode(invalid.encode())==null);
            rejects(()->Protocol.write(data,Protocol.INPUT,Protocol.epochPayload(7,invalid.encode())));
        }
        rejects(()->Protocol.write(data,Protocol.INPUT,new byte[19]));
        rejects(()->Protocol.write(data,Protocol.NAV,Protocol.epochPayload(7,new byte[]{3})));
        rejects(()->Protocol.write(data,Protocol.INPUT_ACK,new byte[]{10}));
        rejects(()->Protocol.write(data,Protocol.ACCEPT,new byte[]{3}));
        ok(Protocol.validPayload(Protocol.ACCEPT,new byte[]{2}));
        ok(Protocol.validPayload(Protocol.NAV,Protocol.epochPayload(7,new byte[]{1})));ok(Protocol.validPayload(Protocol.NAV,Protocol.epochPayload(7,new byte[]{2})));
        // Legacy gesture/navigation packet IDs are rejected on encoding AND decoding.
        for(int legacy:new int[]{9,10,12}){
            rejects(()->Protocol.write(data,legacy,new byte[0]));
            rejects(()->Protocol.read(new DataInputStream(new ByteArrayInputStream(new byte[]{0,0,0,1,(byte)legacy}))));
        }
        for(int id=1;id<=7;id++){
            final int fixedId=id;
            ok(Protocol.hintMessage(id)!=null);
            ok(Protocol.validatedHint(new byte[]{(byte)id})==id);
            ByteArrayOutputStream hintWire=new ByteArrayOutputStream();
            Protocol.write(new DataOutputStream(hintWire),Protocol.HINT,new byte[]{(byte)id});
            Protocol.Packet suggestion=Protocol.read(new DataInputStream(new ByteArrayInputStream(hintWire.toByteArray())));
            ok(suggestion.type()==Protocol.HINT&&Protocol.validatedHint(suggestion.bytes())==fixedId);
        }
        for(byte invalid:new byte[]{0,8,9,-1}){
            ok(Protocol.validatedHint(new byte[]{invalid})==-1);
            rejects(()->Protocol.write(data,Protocol.HINT,new byte[]{invalid}));
            rejects(()->Protocol.read(new DataInputStream(new ByteArrayInputStream(new byte[]{0,0,0,2,(byte)Protocol.HINT,invalid}))));
        }
        ok(Protocol.validatedHint(null)==-1);
        ok(Protocol.validatedHint(new byte[0])==-1);
        rejects(()->Protocol.write(data,Protocol.HINT,new byte[]{1,2}));
        rejects(()->Protocol.write(data,Protocol.HINT_ACK,new byte[]{0}));
        rejects(()->Protocol.write(data,Protocol.PING,new byte[]{1}));
        rejects(()->Protocol.write(data,Protocol.HELLO,new byte[31]));
        rejects(()->Protocol.read(new DataInputStream(new ByteArrayInputStream(new byte[]{0,0,0,3,(byte)Protocol.HINT,1,2}))));
        ok(Protocol.validLength(Protocol.FRAME,13));
        ok(!Protocol.validLength(Protocol.FRAME,12));
        ok(!Protocol.validLength(Protocol.STATS,513));
        byte[] f=Protocol.frame(720,1280,new byte[]{1,2,3},7);
        DataInputStream frame=new DataInputStream(new ByteArrayInputStream(f));ok(frame.readInt()==7&&frame.readInt()==720&&frame.readInt()==1280);ok(Arrays.equals(frame.readAllBytes(),new byte[]{1,2,3}));
        rejects(()->Protocol.frame(0,720,new byte[]{1},7));
        rejects(()->Protocol.frame(100,3000,new byte[]{1},7));
        rejects(()->Protocol.frame(100,100,new byte[0],7));
        ok(Protocol.fingerprint(new byte[0]).equals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"));
        ok(Protocol.INVITATION_MS==500_000L);
        ok(Protocol.validPayload(Protocol.CONTROL_STATUS,Protocol.epochPayload(7,new byte[]{Protocol.INPUT_OK})));
        rejects(()->Protocol.write(data,Protocol.CONTROL_STATUS,Protocol.epochPayload(0,new byte[]{1})));
        rejects(()->Protocol.write(data,Protocol.CONTROL_STATUS,Protocol.epochPayload(7,new byte[]{99})));
        rejects(()->Protocol.write(data,Protocol.INPUT,g.encode()));
        rejects(()->Protocol.write(data,Protocol.INPUT,Protocol.epochPayload(0,g.encode())));
        rejects(()->Protocol.write(data,Protocol.DOUBLE_TAP,Protocol.epochPayload(7,g.encode())));
        Protocol.Gesture tap=new Protocol.Gesture(.5f,.5f,.5f,.5f,70);
        ok(Protocol.validPayload(Protocol.DOUBLE_TAP,Protocol.epochPayload(7,tap.encode())));
        for(int code=0;code<=9;code++){
            ok(Protocol.validPayload(Protocol.INPUT_ACK,new byte[]{(byte)code}));
            ok(!Protocol.inputMessage(code).isEmpty());
        }
        rejects(()->Protocol.frame(720,1280,new byte[]{1},0));
        String[] selected={"Notes","Messaging","Browser"};
        byte[] apps=Protocol.appList(selected);
        ok(Arrays.equals(Protocol.decodeApps(apps),selected));
        ok(Protocol.validPayload(Protocol.APP_LIST,apps));
        ok(Protocol.decodeApps(Protocol.appList(new String[0])).length==0);
        rejects(()->Protocol.appList(new String[]{"bad\nlabel"}));
        rejects(()->Protocol.appList(new String[25]));
        ok(!Protocol.validPayload(Protocol.APP_LIST,new byte[]{25}));
        ok(!Protocol.validPayload(Protocol.APP_LIST,new byte[]{0,1}));
        ok(Protocol.validPayload(Protocol.APP_SWITCH,Protocol.epochPayload(3,new byte[]{23})));
        ok(!Protocol.validPayload(Protocol.APP_SWITCH,Protocol.epochPayload(3,new byte[]{24})));
        ok(!Protocol.validPayload(Protocol.APP_SWITCH,Protocol.epochPayload(0,new byte[]{0})));
        String message="Kumusta! 日本語 😀";
        byte[] text=Protocol.textInput(3,message);
        ok(Protocol.validPayload(Protocol.TEXT_INPUT,text));ok(message.equals(Protocol.decodeText(text)));
        ok(Protocol.validPayload(Protocol.TEXT_INPUT,Protocol.textInput(3,"a".repeat(512))));
        ok(!Protocol.validPayload(Protocol.TEXT_INPUT,Protocol.textInput(3,"a".repeat(513))));
        ok(!Protocol.validPayload(Protocol.TEXT_INPUT,Protocol.textInput(3,"")));
        ok(!Protocol.validPayload(Protocol.TEXT_INPUT,Protocol.textInput(3,"x\u0000")));
        ok(Protocol.validPayload(Protocol.TEXT_INPUT,Protocol.textInput(3,"x\ny")));
        ok(!Protocol.validPayload(Protocol.TEXT_INPUT,Protocol.epochPayload(3,new byte[]{0,(byte)0xC3,0x28})));
        for(byte edit:new byte[]{1,2})ok(Protocol.validPayload(Protocol.TEXT_INPUT,Protocol.epochPayload(3,new byte[]{edit})));
        ok(!Protocol.validPayload(Protocol.TEXT_INPUT,Protocol.epochPayload(3,new byte[]{1,0})));
        ok(!Protocol.validPayload(Protocol.TEXT_INPUT,Protocol.epochPayload(3,new byte[]{3})));
        ok(!Protocol.validPayload(Protocol.TEXT_INPUT,Protocol.textInput(0,"test")));
        ok(Protocol.validPayload(Protocol.TEXT_STATUS,Protocol.epochPayload(3,new byte[]{9})));
        ok(!Protocol.validPayload(Protocol.TEXT_STATUS,Protocol.epochPayload(3,new byte[]{10})));
        byte[] state=Protocol.sessionState(true,432000);
        ok(Protocol.validPayload(Protocol.SESSION_STATE,state));ok(Protocol.sessionSeconds(state)==432000);
        ok(Protocol.validPayload(Protocol.SESSION_STATE,Protocol.sessionState(false,0)));
        ok(!Protocol.validPayload(Protocol.SESSION_STATE,Protocol.sessionState(false,-1)));
        ok(!Protocol.validPayload(Protocol.SESSION_STATE,Protocol.sessionState(false,604801)));
        state[0]=3;ok(!Protocol.validPayload(Protocol.SESSION_STATE,state));
        ok(SessionWindow.duration(5,2)==432000000L);
        ok(SessionWindow.duration(1,0)==60000L);ok(SessionWindow.duration(7,2)==604800000L);
        rejects(()->SessionWindow.duration(0,0));rejects(()->SessionWindow.duration(8,2));
        rejects(()->SessionWindow.duration(Integer.MAX_VALUE,2));rejects(()->SessionWindow.duration(1,3));
        ok(SessionWindow.deadline(1000,1000,SessionWindow.MAX)==604801000L);
        ok(SessionWindow.deadline(1000,1000+SessionWindow.DAY,SessionWindow.MAX)==604801000L);
        ok(SessionWindow.format(432000).equals("5d 00:00:00"));
        System.out.println("PASS "+checks+" protocol and session-window checks");
    }
}
