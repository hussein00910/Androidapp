package com.fernandocejas.android10.sample.app.spaceinvaders;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Generates short arcade-style sound effects procedurally so the game does not depend on
 * bundled audio assets, and plays them through one-shot {@link AudioTrack} instances.
 */
public class SoundEngine {

  private static final int SAMPLE_RATE = 44100;

  private final byte[] shootSound;
  private final byte[] hitSound;
  private final byte[] explosionSound;
  private final byte[] powerUpSound;
  private final byte[] levelUpSound;
  private final byte[] gameOverSound;
  private final byte[] uiSound;

  private final List<AudioTrack> activeTracks = new ArrayList<>();
  private final Random random = new Random();
  private boolean muted;

  public SoundEngine() {
    shootSound = buildTone(1400, 0, 90, true);
    hitSound = buildTone(220, 0, 90, false);
    explosionSound = buildNoise(260);
    powerUpSound = buildSweep(500, 1300, 180);
    levelUpSound = buildSweep(400, 1600, 320);
    gameOverSound = buildSweep(500, 80, 500);
    uiSound = buildTone(900, 0, 40, false);
  }

  public void setMuted(boolean muted) {
    this.muted = muted;
  }

  public boolean isMuted() {
    return muted;
  }

  public void playShoot() {
    play(shootSound);
  }

  public void playHit() {
    play(hitSound);
  }

  public void playExplosion() {
    play(explosionSound);
  }

  public void playPowerUp() {
    play(powerUpSound);
  }

  public void playLevelUp() {
    play(levelUpSound);
  }

  public void playGameOver() {
    play(gameOverSound);
  }

  public void playUi() {
    play(uiSound);
  }

  private void play(byte[] data) {
    if (muted || data == null) {
      return;
    }
    cleanupFinishedTracks();
    try {
      AudioTrack track = new AudioTrack(AudioManager.STREAM_MUSIC, SAMPLE_RATE,
          AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT, data.length,
          AudioTrack.MODE_STATIC);
      track.write(data, 0, data.length);
      track.play();
      activeTracks.add(track);
    } catch (RuntimeException ignored) {
      // Sound is best-effort; never let audio failures break gameplay.
    }
  }

  private void cleanupFinishedTracks() {
    Iterator<AudioTrack> iterator = activeTracks.iterator();
    while (iterator.hasNext()) {
      AudioTrack track = iterator.next();
      if (track.getPlayState() != AudioTrack.PLAYSTATE_PLAYING) {
        track.release();
        iterator.remove();
      }
    }
  }

  /** Releases all currently playing tracks. Call from the activity's onDestroy. */
  public void release() {
    for (AudioTrack track : activeTracks) {
      track.release();
    }
    activeTracks.clear();
  }

  private byte[] buildTone(float frequency, float unusedEndFreq, int durationMs, boolean square) {
    int frames = SAMPLE_RATE * durationMs / 1000;
    short[] samples = new short[frames];
    for (int i = 0; i < frames; i++) {
      float t = i / (float) SAMPLE_RATE;
      float progress = i / (float) frames;
      double angle = 2.0 * Math.PI * frequency * t;
      float wave = square ? (float) Math.signum(Math.sin(angle)) : (float) Math.sin(angle);
      float envelope = 1f - progress;
      samples[i] = (short) (wave * envelope * Short.MAX_VALUE * 0.5f);
    }
    return toBytes(samples);
  }

  private byte[] buildSweep(float startFreq, float endFreq, int durationMs) {
    int frames = SAMPLE_RATE * durationMs / 1000;
    short[] samples = new short[frames];
    double angle = 0;
    for (int i = 0; i < frames; i++) {
      float progress = i / (float) frames;
      float freq = startFreq + (endFreq - startFreq) * progress;
      angle += 2.0 * Math.PI * freq / SAMPLE_RATE;
      float envelope = 1f - progress * 0.85f;
      samples[i] = (short) (Math.sin(angle) * envelope * Short.MAX_VALUE * 0.5f);
    }
    return toBytes(samples);
  }

  private byte[] buildNoise(int durationMs) {
    int frames = SAMPLE_RATE * durationMs / 1000;
    short[] samples = new short[frames];
    for (int i = 0; i < frames; i++) {
      float progress = i / (float) frames;
      float envelope = 1f - progress;
      float noise = random.nextFloat() * 2f - 1f;
      samples[i] = (short) (noise * envelope * Short.MAX_VALUE * 0.4f);
    }
    return toBytes(samples);
  }

  private byte[] toBytes(short[] samples) {
    byte[] bytes = new byte[samples.length * 2];
    for (int i = 0; i < samples.length; i++) {
      bytes[i * 2] = (byte) (samples[i] & 0xFF);
      bytes[i * 2 + 1] = (byte) ((samples[i] >> 8) & 0xFF);
    }
    return bytes;
  }
}
