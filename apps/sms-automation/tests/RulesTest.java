package com.geo.smsautomation;
public final class RulesTest {
 public static void main(String[] args) {
  check("+639171234567".equals(Rules.normalize("0917 123 4567")), "PH local");
  check("+639171234567".equals(Rules.normalize("639171234567")), "PH international");
  check("+12025550123".equals(Rules.normalize("0012025550123")), "International prefix");
  check(Rules.normalize("*123#")==null, "USSD blocked");
  check(Rules.normalize("1234")==null, "Short code blocked");
  Rules.Parsed p=Rules.parse("09171234567\n+639171234567\ninvalid\n+12025550123");
  check(p.numbers.size()==2&&p.invalid==1&&p.duplicate==1,"Parser validation");
  check(Rules.MAX_BATCH==25&&Rules.MAX_DAY==50&&Rules.MAX_HOUR==20&&Rules.GAP==60000L,"Pacing defaults");
  System.out.println("All 7 checks passed.");
 }
 static void check(boolean condition,String name){if(!condition)throw new AssertionError(name);}
}
