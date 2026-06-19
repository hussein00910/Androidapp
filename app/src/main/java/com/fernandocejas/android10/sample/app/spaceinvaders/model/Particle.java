package com.fernandocejas.android10.sample.app.spaceinvaders.model;

/**
 * A short-lived explosion/sparkle fragment used for visual polish.
 */
public class Particle {

  public float x;
  public float y;
  public float vx;
  public float vy;
  public float life;
  public final float maxLife;
  public final int color;
  public final float size;

  public Particle(float x, float y, float vx, float vy, float life, int color, float size) {
    this.x = x;
    this.y = y;
    this.vx = vx;
    this.vy = vy;
    this.life = life;
    this.maxLife = life;
    this.color = color;
    this.size = size;
  }

  /** Advances the particle, returns false once it should be removed. */
  public boolean update(float deltaSeconds) {
    x += vx * deltaSeconds;
    y += vy * deltaSeconds;
    vy += 60f * deltaSeconds;
    life -= deltaSeconds;
    return life > 0;
  }

  public float lifeRatio() {
    return Math.max(0f, life / maxLife);
  }
}
