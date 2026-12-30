package com.geo.neonblocks;
import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;

public final class MainActivity extends Activity {
    private GameView game;
    @Override public void onCreate(Bundle state){super.onCreate(state);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);game=new GameView(this);setContentView(game);immersive();}
    private void immersive(){getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);}
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus){immersive();if(game!=null)game.wake();}else if(game!=null)game.suspend();}
    @Override protected void onPause(){super.onPause();if(game!=null)game.suspend();}
    @Override protected void onResume(){super.onResume();if(game!=null)game.wake();}
    @Override protected void onDestroy(){if(game!=null)game.release();super.onDestroy();}
    @Override public void onBackPressed(){if(game!=null&&!game.isPaused()){game.pauseGame();return;}super.onBackPressed();}
}
