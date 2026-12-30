package com.geo.geoflow;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

public class ReplyTemplatesTest {
    @Test public void utf8BomAndLines()throws Exception{
        List<String> list=ReplyTemplates.read(new ByteArrayInputStream("\uFEFFSalamat!\r\n\r\n Babalikan kita. \nMabuting araw!\r".getBytes(StandardCharsets.UTF_8)));
        assertEquals(Arrays.asList("Salamat!","Babalikan kita.","Mabuting araw!"),list);
    }
    @Test public void rotationWrapAndIsolation(){
        ArrayList<String> list=new ArrayList<>(Arrays.asList("A","B","C"));
        ReplyTemplates pool=new ReplyTemplates(list);list.clear();
        assertEquals(3,pool.size());
        assertEquals("A",pool.current());assertEquals(1,pool.position());
        pool.advance();assertEquals("B",pool.current());
        pool.advance();assertEquals("C",pool.current());
        pool.advance();assertEquals("A",pool.current());
        pool.messages().clear();assertEquals(3,pool.size());
    }
    @Test public void singleMultilineTemplate(){
        ReplyTemplates pool=new ReplyTemplates(Collections.singletonList("Salamat!\nBabalikan kita."));
        assertEquals("Salamat!\nBabalikan kita.",pool.current());
        pool.advance();assertEquals(1,pool.position());
    }
    @Test public void rejectsEmptyAndOverlong(){
        for(String value:new String[]{"","\n \r","a".repeat(501),"hi"+(char)0+"there"}){
            try{ReplyTemplates.parse(value);fail("Expected invalid template");}catch(IllegalArgumentException expected){}
        }
        assertEquals(500,ReplyTemplates.parse("a".repeat(500)).get(0).length());
    }
    @Test public void maxMessageCount(){
        assertEquals(500,ReplyTemplates.parse("a\n".repeat(500)).size());
        try{ReplyTemplates.parse("a\n".repeat(501));fail("Expected limit");}catch(IllegalArgumentException expected){}
    }
    @Test public void byteLimitAndUtf8Validation()throws Exception{
        for(byte[] bytes:new byte[][]{new byte[ReplyTemplates.MAX_BYTES+1],new byte[]{(byte)0xC3,(byte)0x28}}){
            try{ReplyTemplates.read(new ByteArrayInputStream(bytes));fail("Expected IOException");}catch(IOException expected){}
        }
    }
}
