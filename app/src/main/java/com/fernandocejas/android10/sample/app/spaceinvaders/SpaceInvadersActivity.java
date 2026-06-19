package com.fernandocejas.android10.sample.app.spaceinvaders;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Window;
import android.view.WindowManager;

/**
 * Hosts the Space Invaders {@link GameView} in an immersive, always-on-screen window.
 */
public class SpaceInvadersActivity extends Activity {

  private GameView gameView;

  public static Intent getCallingIntent(Context context) {
    return new Intent(context, SpaceInvadersActivity.class);
  }

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    requestWindowFeature(Window.FEATURE_NO_TITLE);
    getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
        WindowManager.LayoutParams.FLAG_FULLSCREEN);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    gameView = new GameView(this);
    setContentView(gameView);
  }

  @Override
  protected void onPause() {
    super.onPause();
    gameView.onActivityPause();
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    gameView.release();
  }
}
