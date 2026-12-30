package com.geo.geoflow;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import java.io.*;
import java.util.*;
import static com.geo.geoflow.Routine.*;
import static org.junit.Assert.*;

public class BackupTest {
    private void reject(String data){
        try{Codec.unpack(data);fail("Tinanggap ang sirang dokumento");}
        catch(org.json.JSONException | IllegalArgumentException expected){}
    }
    @Test public void loadsLegacyPreferencesWithDefaults() throws Exception {
        String raw="{\"id\":\"old\",\"name\":\"Geo\",\"rounds\":1,\"countdown\":3,\"steps\":["
                +"{\"kind\":\"OPEN\",\"pkg\":\"@practice\",\"label\":\"Practice\",\"class\":\"\","
                +"\"x\":5000,\"y\":5000,\"x2\":5000,\"y2\":2500,\"duration\":85,\"delay\":2200}]}";
        Routine old=Codec.decode(new JSONObject(raw),false);
        assertEquals("old",old.id);assertEquals(0,old.roundGap);assertFalse(old.pinned);
        assertEquals(1,old.steps.get(0).repeats);assertNull(old.error());
    }
    @Test public void importIsIndependentAndPreservesContent() throws Exception {
        Routine r=rehearsal();r.roundGap=300;r.pinned=true;
        Step t=new Step(Kind.TEXT);t.text="Hi 🌤 \"{Geo}\" / #";r.steps.add(t);
        String data=Codec.pack(Arrays.asList(r,facebook(true),new Routine("Draft")));
        ArrayList<Routine> a=Codec.unpack(data);
        assertEquals(3,a.size());assertNotEquals(r.id,a.get(0).id);assertTrue(a.get(0).pinned);
        assertEquals(300,a.get(0).roundGap);assertEquals(t.text,a.get(0).steps.get(4).text);
        assertEquals(95,a.get(0).steps.get(1).interval);assertTrue(a.get(2).steps.isEmpty());
        assertEquals(LITE,a.get(1).steps.get(0).pkg);
    }
    @Test public void rejectInvalidMetadataAndTrailingDocuments() throws Exception {
        String data=Codec.pack(Collections.singletonList(demo()));
        reject(data+"{}");reject("[]");reject("{\"version\":1}");
        reject(new JSONObject(data).put("version",2).toString());
        reject(new JSONObject(data).put("routines",new JSONArray()).toString());
        reject("{\"a\":[[[[[[[[[[[1]]]]]]]]]]]}");
    }
    @Test public void rejectBadStepsAndUnknownTargetsAtomically() throws Exception {
        String raw=Codec.pack(Arrays.asList(demo(),demo()));
        JSONObject file=new JSONObject(raw);
        JSONObject second=file.getJSONArray("routines").getJSONObject(1);
        JSONArray steps=second.getJSONArray("steps");
        JSONObject tap=steps.getJSONObject(1);
        tap.put("repeats",0);reject(file.toString());tap.put("repeats",1);
        tap.put("x",11111);reject(file.toString());tap.put("x","50");reject(file.toString());
        tap.put("x",5000);tap.put("kind","UNKNOWN");reject(file.toString());tap.put("kind","TAP");
        steps.getJSONObject(0).put("pkg","com.geo.geoflow");reject(file.toString());
    }
    @Test public void rejectOversizeAndMalformedUtf8() throws Exception {
        assertEquals("{}",Codec.read(new ByteArrayInputStream(new byte[]{123,125})));
        for(byte[] b:new byte[][]{new byte[Codec.MAX_BYTES+1],new byte[]{(byte)0xff}}){
            try{Codec.read(new ByteArrayInputStream(b));fail("size / utf8");}
            catch(IOException expected){}
        }
    }
}
