package com.geo.smarttextscanner;
import static org.junit.Assert.assertEquals;
import java.util.Arrays;
import org.junit.Test;

public class TextMergerTest {
    @Test public void stitchesOverlap() {
        assertEquals(Arrays.asList("three"), TextMerger.newLines(Arrays.asList("one", "two"), Arrays.asList("one", "two", "three")));
    }
    @Test public void skipsRepeatedFrame() {
        assertEquals(0, TextMerger.newLines(Arrays.asList("one", "two"), Arrays.asList("one", "two")).size());
    }
}
