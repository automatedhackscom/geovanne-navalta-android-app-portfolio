package com.geo.smsautomation;
public final class PaceTest {
 public static void main(String[] args){
  Pace defaults=new Pace(60,1,20,50,25,false,true,true);
  check(defaults.gap()==60000 && defaults.minute==1,"Defaults");
  Pace high=new Pace(0,100,100,100,100,true,false,false);
  check(high.seconds==15 && high.minute==4,"Burst ceilings");
  check(high.hour==20 && high.day==50 && high.batch==25,"Outer ceilings");
  check(high.paused && !high.motion && !high.haptic,"Boolean settings");
  Pace low=new Pace(99999,0,0,0,0,false,true,false);
  check(low.seconds==3600 && low.gap()==3600000,"Maximum gap");
  check(low.minute==1 && low.hour==1 && low.day==1 && low.batch==1,"Minimum settings");
  check(new Pace(30,2,10,30,12,false,true,true).summary().contains("30s"),"Custom rate");
  System.out.println("All 7 pacing checks passed.");
 }
 static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
}
