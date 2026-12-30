package com.geo.countdown;

import java.math.BigInteger;

/** All user-entered durations and countdown deadlines are exact decimal integers. */
final class SecondsMath {
    static final BigInteger ZERO = BigInteger.ZERO;
    static final BigInteger THOUSAND = BigInteger.valueOf(1000);
    static BigInteger parseSeconds(String raw) {
        String s = raw.trim();
        if (s.isEmpty() || !s.matches("[0-9]+")) throw new IllegalArgumentException("Enter whole seconds.");
        BigInteger n = new BigInteger(s);
        if (n.signum() <= 0) throw new IllegalArgumentException("Seconds must be greater than zero.");
        return n;
    }
    static BigInteger ms(BigInteger seconds) { return seconds.multiply(THOUSAND); }
    static BigInteger seconds(BigInteger ms) {
        return ms.max(ZERO).add(BigInteger.valueOf(999)).divide(THOUSAND);
    }
    static BigInteger remaining(BigInteger end, long now) {
        return end.subtract(BigInteger.valueOf(now)).max(ZERO);
    }
    static float fraction(BigInteger remaining, BigInteger total) {
        if (total.signum()<=0) return 1f;
        return new java.math.BigDecimal(remaining.max(ZERO).min(total))
                .divide(new java.math.BigDecimal(total), 6, java.math.RoundingMode.HALF_UP).floatValue();
    }
    static long alarmDelay(BigInteger remaining) {
        // A bounded scheduling checkpoint, not a duration limit.
        return remaining.max(BigInteger.ONE).min(BigInteger.valueOf(7L*24*60*60*1000)).longValueExact();
    }
}
