package com.geo.smarttextscanner;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.List;

public class AdvancedLogicTest {
    @Test public void scrollingRetainsDistantRepetition(){assertEquals(List.of("repeat"),ScanLogic.scrollMerge(List.of("repeat","other"),List.of("repeat")));}
    @Test public void scrollingRemovesSuffixOverlap(){assertEquals(List.of("new"),ScanLogic.scrollMerge(List.of("long previous line"),List.of("long previous line","new")));}
    @Test public void adaptiveCadence(){assertEquals(1400,ScanLogic.interval(500,700,0,true,false));assertEquals(1000,ScanLogic.interval(500,0,0,false,true));}
    @Test public void undoRedo(){EditorHistory e=new EditorHistory();e.record("a","b");assertEquals("a",e.undo("b"));assertEquals("b",e.redo("a"));}
    @Test public void paragraphReconstruction(){assertEquals("document",ScanLogic.paragraph(List.of("docu-","ment")));}
    @Test public void jsonEscape(){assertEquals("\"a\\n\\\"b\"",ExportFormats.json("a\n\"b"));}
    @Test public void csvSafe(){assertTrue(ExportFormats.csv("=1+1").contains("'=1+1"));}
    @Test public void invalidQuad(){assertFalse(QuadDetector.valid(new float[]{0,0,100,100,100,0,0,100},100,100));}
}
