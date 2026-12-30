package android.os;
import java.util.*;
public class Handler {
 public static long clock=0;
 static class Entry {long due;Runnable task;Entry(long d,Runnable t){due=d;task=t;}}
 static PriorityQueue<Entry> q=new PriorityQueue<>(Comparator.comparingLong(e->e.due));
 public Handler(Looper l){}
 public boolean postDelayed(Runnable r,long ms){q.add(new Entry(clock+ms,r));return true;}
 public void removeCallbacksAndMessages(Object ignored){q.clear();}
 public static void drain(){int i=0;while(!q.isEmpty()){if(++i>10000)throw new AssertionError("Infinite schedule");Entry e=q.remove();clock=e.due;e.task.run();}}
}
