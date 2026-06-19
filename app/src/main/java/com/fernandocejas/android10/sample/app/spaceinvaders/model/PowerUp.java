package com.fernandocejas.android10.sample.app.spaceinvaders.model;

/**
 * A collectible capsule dropped by destroyed aliens.
 */
public class PowerUp {

  /** The kind of bonus a capsule grants once collected by the player. */
  public enum Type {
    SHIELD,
    RAPID_FIRE,
    MULTI_SHOT,
    EXTRA_LIFE
  }

  public float x;
  public float y;
  public final float size;
  public final Type type;

  public PowerUp(float x, float y, float size, Type type) {
    this.x = x;
    this.y = y;
    this.size = size;
    this.type = type;
  }
}
