package com.geo.countdown;
import java.math.BigInteger;
public class TaskPresentationTest {
    static void check(boolean condition,String label){
        if(!condition)throw new AssertionError(label);
        System.out.println("PASS "+label);
    }
    public static void main(String[] args){
        check(TaskPresentation.statusLabel("SAVED").contains("Not started"),"saved sessions explicitly displayed");
        for(String status:new String[]{"RUNNING","PAUSED","COMPLETED","STOPPED"})
            check(TaskPresentation.statusLabel(status).equals(status),"history status "+status);
        check(SessionMath.eventFor("pause").equals("PAUSE"),"pause event");
        check(SessionMath.eventFor("resume").equals("RESUME"),"resume event");
        check(SessionMath.eventFor("complete").equals("COMPLETED"),"completion event");
        check(SessionMath.eventFor("reset").equals("RESET"),"reset event");
        check(SessionMath.eventFor("rebase")==null&&SessionMath.eventFor("silence")==null,"recovery and silence do not duplicate visual events");
        check(SessionMath.used(new BigInteger("50000000"),new BigInteger("49997000")).equals(BigInteger.valueOf(3000)),"active interval exact milliseconds");
        check(SessionMath.used(BigInteger.ONE,BigInteger.TEN).signum()==0,"negative active interval clamped");
        check(SessionMath.used(new BigInteger("999999999999999999999999999999999999"),BigInteger.ONE).equals(new BigInteger("999999999999999999999999999999999998")),"arbitrary precision active duration");
    }
}
