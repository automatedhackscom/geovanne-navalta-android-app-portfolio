package com.geo.geoflow;

/** Moves only after the current action is acknowledged. All positions are zero based. */
final class RunCursor {
    final Routine routine;
    int index, round, repeat;
    boolean done;
    RunCursor(Routine snapshot) { routine=snapshot; }
    Routine.Step step(){return routine.steps.get(index);}
    int advance(){
        if(done)throw new IllegalStateException("Tapos na.");
        Routine.Step s=step();
        if(repeat+1<s.repeats){ repeat++;return s.interval; }
        repeat=0;
        int gap=s.kind==Routine.Kind.WAIT || s.kind==Routine.Kind.PAUSE ? 0 : s.delay;
        if(index+1<routine.steps.size())index++;
        else if(round+1<routine.rounds){ index=0;round++;gap+=routine.roundGap; }
        else done=true;
        return gap;
    }
    String progress(){
        return (index+1)+"/"+routine.steps.size()+(routine.rounds>1?" · R"+(round+1):"")
                +(step().repeats>1?" · ×"+(repeat+1):"");
    }
}
