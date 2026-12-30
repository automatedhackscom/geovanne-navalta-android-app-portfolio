package com.geo.geoflow;

import java.util.ArrayDeque;

/** One editor session. A multi-gesture insertion is one change. */
final class EditHistory {
    private static final int LIMIT=25;
    private final ArrayDeque<Routine> past=new ArrayDeque<>(), future=new ArrayDeque<>();
    void clear(){past.clear();future.clear();}
    void remember(Routine current){
        if(past.size()==LIMIT)past.removeFirst();
        past.addLast(current.copy(false));future.clear();
    }
    boolean canUndo(){return !past.isEmpty();}
    boolean canRedo(){return !future.isEmpty();}
    Routine change(Routine current,boolean undo){
        ArrayDeque<Routine> source=undo?past:future, dest=undo?future:past;
        if(source.isEmpty() || !source.getLast().id.equals(current.id))return current;
        dest.addLast(current.copy(false));
        return source.removeLast();
    }
}
