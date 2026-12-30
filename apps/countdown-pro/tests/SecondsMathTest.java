package com.geo.countdown;

import java.math.BigInteger;

public class SecondsMathTest {
    static void check(boolean condition,String label){
        if(!condition)throw new AssertionError(label);System.out.println("PASS "+label);
    }
    public static void main(String[] args){
        BigInteger tenMillion=SecondsMath.parseSeconds("10000000");
        check(tenMillion.equals(BigInteger.valueOf(10000000)),"10 million seconds accepted");
        check(SecondsMath.ms(tenMillion).equals(new BigInteger("10000000000")),"10 million seconds converts exactly");
        BigInteger huge=SecondsMath.parseSeconds("999999999999999999999999999999999999999999999999999999");
        BigInteger ms=SecondsMath.ms(huge);
        check(SecondsMath.seconds(ms).equals(huge),"arbitrary precision round trip");
        check(ms.compareTo(BigInteger.valueOf(Long.MAX_VALUE))>0,"supports values beyond signed long milliseconds");
        check(SecondsMath.remaining(ms.add(BigInteger.valueOf(1234)),1234).equals(ms),"deadline math");
        check(SecondsMath.remaining(BigInteger.TEN,15).signum()==0,"expired deadline clamps to zero");
        check(SecondsMath.seconds(BigInteger.ONE).equals(BigInteger.ONE),"1 ms still displays 1 second");
        check(SecondsMath.seconds(BigInteger.valueOf(1001)).equals(BigInteger.TWO),"ceil remaining seconds");
        check(SecondsMath.fraction(ms.divide(BigInteger.TWO),ms)==.5f,"ring progress for huge timers");
        check(SecondsMath.alarmDelay(ms)==604800000L,"large timer schedules a bounded checkpoint");
        for(String invalid:new String[]{"","0","-1","1.5","abc","1e9","12,000"}){
            boolean rejected=false;try{SecondsMath.parseSeconds(invalid);}catch(IllegalArgumentException e){rejected=true;}
            check(rejected,"invalid input rejected: "+invalid);
        }
    }
}
