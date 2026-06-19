package com.fernandocejas.android10.sample.app.spaceinvaders.model;

/**
 * A single point of the scrolling parallax starfield background.
 */
public class Star {

  public float x;
  public float y;
  public final float speed;
  public final float radius;
  public final float twinklePhase;

  public Star(float x, float y, float speed, float radius) {
    this.x = x;
    this.y = y;
    this.speed = speed;
    this.radius = radius;
    this.twinklePhase = (float) (Math.random() * Math.PI * 2);
  }
}
