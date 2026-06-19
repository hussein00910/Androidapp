package com.fernandocejas.android10.sample.app.spaceinvaders;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Persists the player's best score and audio preference across game sessions.
 */
public class HighScoreStore {

  private static final String PREFS_NAME = "space_invaders_prefs";
  private static final String KEY_HIGH_SCORE = "high_score";
  private static final String KEY_MUTED = "muted";

  private final SharedPreferences prefs;

  public HighScoreStore(Context context) {
    prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
  }

  public int getHighScore() {
    return prefs.getInt(KEY_HIGH_SCORE, 0);
  }

  /** Saves the score if it beats the current best. Returns true on a new high score. */
  public boolean submitScore(int score) {
    if (score > getHighScore()) {
      prefs.edit().putInt(KEY_HIGH_SCORE, score).apply();
      return true;
    }
    return false;
  }

  public boolean isMuted() {
    return prefs.getBoolean(KEY_MUTED, false);
  }

  public void setMuted(boolean muted) {
    prefs.edit().putBoolean(KEY_MUTED, muted).apply();
  }
}
