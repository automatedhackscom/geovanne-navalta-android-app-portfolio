package com.geo.countdown;
import java.math.BigInteger;
final class SessionMath {
    static String eventFor(String action){
        switch(action){
            case "pause":return "PAUSE";
            case "resume":return "RESUME";
            case "complete":return "COMPLETED";
            case "reset":return "RESET";
            default:return null;
        }
    }
    static BigInteger used(BigInteger begin,BigInteger end){
        return begin.subtract(end).max(BigInteger.ZERO);
    }
}
