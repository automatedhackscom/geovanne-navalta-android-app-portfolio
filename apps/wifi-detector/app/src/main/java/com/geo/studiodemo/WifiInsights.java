package com.geo.studiodemo;

import java.util.*;

/** Offline analytics; Android-independent so calculations can be host-tested. */
final class WifiInsights {
    private WifiInsights() {}
    static final class Reading {
        final String id, name, security; final int mhz, channel, dbm, width, center0; final long seen;
        Reading(String id,String name,String security,int mhz,int channel,int dbm,int width,int center0,long seen) {
            this.id=id; this.name=name; this.security=security; this.mhz=mhz; this.channel=channel; this.dbm=dbm; this.width=width; this.center0=center0; this.seen=seen;
        }
        String band() { return WifiDetails.band(mhz); }
        boolean identified() { return id != null && id.matches("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}") && !id.equalsIgnoreCase("02:00:00:00:00:00") && !id.equalsIgnoreCase("00:00:00:00:00:00"); }
        String key() { return id.toLowerCase(Locale.ROOT); }
    }
    static final class Sample {
        final long time; final int dbm;
        Sample(long time,int dbm) {this.time=time;this.dbm=dbm;}
    }
    static final class Track {
        String name; final ArrayList<Sample> samples=new ArrayList<>();
    }
    static final class Session {
        final LinkedHashMap<String,Track> tracks=new LinkedHashMap<>(16,0.75f,true);
        private Map<String,String> previous=null;
        long lastSeen=0; int snapshots=0; boolean compared=false;
        final List<String> added=new ArrayList<>(), missing=new ArrayList<>();
        int unchanged=0;
        boolean accept(List<Reading> rows) {
            long newest=0; for(Reading r:rows) newest=Math.max(newest,r.seen);
            // An empty or unchanged cache is not proof that a network disappeared.
            if(newest<=lastSeen) return false;
            Map<String,String> now=new LinkedHashMap<>();
            for(Reading r:rows) {
                if(!r.identified() || r.seen<=0 || newest-r.seen>30_000_000L) continue;
                String key=r.key(); now.put(key,r.name+" ("+key+")");
                Track t=tracks.get(key); if(t==null){ t=new Track(); tracks.put(key,t); }
                t.name=r.name;
                if(t.samples.isEmpty() || r.seen>t.samples.get(t.samples.size()-1).time) {
                    t.samples.add(new Sample(r.seen,r.dbm)); if(t.samples.size()>60)t.samples.remove(0);
                }
                while(tracks.size()>256) tracks.remove(tracks.keySet().iterator().next());
            }
            if(now.isEmpty()) return false;
            added.clear();missing.clear();unchanged=0;compared=previous!=null;
            if(compared){for(String key:now.keySet())if(!previous.containsKey(key))added.add(now.get(key));else unchanged++;
                for(String key:previous.keySet())if(!now.containsKey(key))missing.add(previous.get(key));}
            previous=now;lastSeen=newest;snapshots++;return true;
        }
    }
    static Map<String,Integer> bands(List<Reading> rows){Map<String,Integer> out=new LinkedHashMap<>();for(String b:new String[]{"2.4 GHz","5 GHz","6 GHz","60 GHz","Other"})out.put(b,0);for(Reading r:rows)out.put(r.band(),out.get(r.band())+1);return out;}
    static Map<String,Integer> channels(List<Reading> rows){Map<String,Integer> out=new LinkedHashMap<>();List<Reading> ordered=new ArrayList<>(rows);ordered.sort(Comparator.comparingInt(r->r.mhz));for(Reading r:ordered){String k=r.band()+" / "+(r.channel>0?"Ch "+r.channel:"Unknown")+" / "+r.mhz+" MHz";out.put(k,out.getOrDefault(k,0)+1);}return out;}
    static String risk(String sec){String s=sec.toLowerCase(Locale.ROOT);if(s.equals("wep")||s.equals("wpa personal")||s.equals("wpa / wpa2 personal"))return "Legacy security";if(s.equals("open (advertised)")||s.contains("open transition"))return "Open / open transition";if(s.equals("unknown")||s.contains("unspecified")||s.equals("personal (psk)"))return "Unknown / inspect";return "Other advertised protection";}
    /** Weighted overlap of observed 2.4 GHz APs with 20 MHz candidates; not airtime or throughput. */
    static double score(List<Reading> rows,int candidate){int center=2407+5*candidate;double sum=0;for(Reading r:rows){if(!r.band().equals("2.4 GHz"))continue;int width=r.width==1?40:20;int apCenter=r.center0>=2400&&r.center0<=2500?r.center0:r.mhz;double overlap=Math.max(0,Math.min(center+10.0,apCenter+width/2.0)-Math.max(center-10.0,apCenter-width/2.0));sum+=overlap/20.0*Math.pow(10,(Math.max(-100,Math.min(-20,r.dbm))+70)/10.0);}return sum;}
    static int recommended(List<Reading> rows){boolean found=false;for(Reading r:rows)if(r.band().equals("2.4 GHz"))found=true;if(!found)return -1;int best=1;for(int c:new int[]{6,11})if(score(rows,c)<score(rows,best))best=c;return best;}
    static String csvCell(String s){if(s==null)s="";String trimmed=s.trim();if(!trimmed.isEmpty()&&"=+-@".indexOf(trimmed.charAt(0))>=0)s="'"+s;if(s.startsWith("\t")||s.startsWith("\r")||s.startsWith("\n"))s="'"+s;return "\""+s.replace("\"","\"\"")+"\"";}
}
