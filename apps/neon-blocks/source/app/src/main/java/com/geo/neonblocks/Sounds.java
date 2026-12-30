package com.geo.neonblocks;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import java.util.HashSet;
final class Sounds {
    static final int MOVE=0,ROTATE=1,DROP=2,CLEAR=3,LEVEL=4,OVER=5,CLICK=6,HOLD=7;
    private final SoundPool pool; private final int[] ids=new int[8]; private final HashSet<Integer> ready=new HashSet<>();
    private boolean closed;
    Sounds(Context c){pool=new SoundPool.Builder().setMaxStreams(5).setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();pool.setOnLoadCompleteListener((p,id,status)->{if(status==0)ready.add(id);});int[] res={R.raw.move,R.raw.rotate,R.raw.drop,R.raw.clear,R.raw.level,R.raw.over,R.raw.click,R.raw.hold};for(int i=0;i<res.length;i++)ids[i]=pool.load(c,res[i],1);}
    void play(int effect){if(!closed&&ready.contains(ids[effect]))pool.play(ids[effect],.68f,.68f,1,0,1f);}
    void pause(){if(!closed)pool.autoPause();}
    void resume(){if(!closed)pool.autoResume();}
    void release(){if(!closed){closed=true;pool.release();}}
}
