package com.fernandocejas.android10.sample.app.spaceinvaders.model;

/**
 * A single projectile fired either by the player or by an alien.
 */
public class Bullet {

  public float x;
  public float y;
  public final float width;
  public final float height;
  public final float speedY;
  public final boolean fromPlayer;

  public Bullet(float x, float y, float width, float height, float speedY, boolean fromPlayer) {
    this.x = x;
    this.y = y;
    this.width = width;
    this.height = height;
    this.speedY = speedY;
    this.fromPlayer = fromPlayer;
  }

  public void update(float deltaSeconds) {
    y += speedY * deltaSeconds;
  }

  public boolean intersects(float left, float top, float right, float bottom) {
    return x < right && x + width > left && y < bottom && y + height > top;
  }
}
