package com.geo.geoflow;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Immutable local templates with deterministic round-robin selection. */
final class ReplyTemplates {
    static final int MAX_BYTES=256*1024, MAX_MESSAGES=500;
    private final List<String> messages;
    private int next;
    ReplyTemplates(List<String> values){
        if(values==null||values.isEmpty()||values.size()>MAX_MESSAGES)
            throw new IllegalArgumentException("Kailangan ng 1–500 reply messages.");
        ArrayList<String> clean=new ArrayList<>();
        for(String value:values){
            if(!ReplyPolicy.validTemplate(value))
                throw new IllegalArgumentException("Ang bawat reply ay dapat 1–500 characters.");
            clean.add(value.trim());
        }
        messages=Collections.unmodifiableList(clean);
    }
    static List<String> read(InputStream input)throws IOException{
        if(input==null)throw new IOException("Hindi mabasa ang TXT file.");
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();
        byte[] chunk=new byte[4096];int read;
        while((read=input.read(chunk))!=-1){
            if(read==0)throw new IOException("Hindi tuloy-tuloy ang pagbabasa ng TXT.");
            if(buffer.size()+read>MAX_BYTES)throw new IOException("Maximum 256 KB ang TXT file.");
            buffer.write(chunk,0,read);
        }
        final String text;
        try{
            text=StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(buffer.toByteArray())).toString();
        }catch(CharacterCodingException e){throw new IOException("Gumamit ng UTF-8 TXT file.",e);}
        return parse(text);
    }
    static List<String> parse(String input){
        if(input==null)throw new IllegalArgumentException("Walang reply messages.");
        if(input.startsWith("\uFEFF"))input=input.substring(1);
        if(input.indexOf(0)>=0)throw new IllegalArgumentException("Hindi valid na plain TXT file.");
        ArrayList<String> values=new ArrayList<>();
        String[] lines=input.split("\\r\\n|\\n|\\r",-1);
        for(int i=0;i<lines.length;i++){
            String line=lines[i].trim();
            if(line.isEmpty())continue;
            if(line.length()>500)throw new IllegalArgumentException("Line "+(i+1)+" ay lampas sa 500 characters.");
            if(values.size()>=MAX_MESSAGES)throw new IllegalArgumentException("Maximum 500 reply messages.");
            values.add(line);
        }
        return new ReplyTemplates(values).messages();
    }
    List<String> messages(){return new ArrayList<>(messages);}
    int size(){return messages.size();}
    String current(){return messages.get(next);}
    int position(){return next+1;}
    void advance(){next=(next+1)%messages.size();}
}
