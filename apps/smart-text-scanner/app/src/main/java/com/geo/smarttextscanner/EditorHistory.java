package com.geo.smarttextscanner;
import java.util.ArrayDeque;
/** Bounded undo/redo, including OCR appends. */
final class EditorHistory {
    private final ArrayDeque<String> undo=new ArrayDeque<>(),redo=new ArrayDeque<>();
    private static final int LIMIT=40, MAX_CHARS=2000000;
    void record(String before,String after) { if(!before.equals(after)){push(undo,before);redo.clear();} }
    String undo(String current){if(undo.isEmpty())return current;push(redo,current);return undo.removeLast();}
    String redo(String current){if(redo.isEmpty())return current;push(undo,current);return redo.removeLast();}
    void clear(){undo.clear();redo.clear();}
    private void push(ArrayDeque<String> stack,String value){
        if(value.length()>MAX_CHARS){stack.clear();return;}
        stack.addLast(value);int total=0;for(String s:stack)total+=s.length();
        while(stack.size()>LIMIT || total>MAX_CHARS)total-=stack.removeFirst().length();
    }
}
