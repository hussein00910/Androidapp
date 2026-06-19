package com.fernandocejas.android10.sample.app.spaceinvaders.model;

/**
 * An invader in the formation. Elite aliens (maxHealth &gt; 1) flash when damaged
 * and require multiple hits before being destroyed.
 */
public class Alien {

  public float x;
  public float y;
  public final float width;
  public final float height;
  public final int row;
  public final int maxHealth;
  public int health;
  public boolean alive = true;
  public final float animPhase;
  public float hitFlashTimer;

  public Alien(float x, float y, float width, float height, int row, int maxHealth) {
    this.x = x;
    this.y = y;
    this.width = width;
    this.height = height;
    this.row = row;
    this.maxHealth = maxHealth;
    this.health = maxHealth;
    this.animPhase = (float) (Math.random() * Math.PI * 2);
  }

  /** Registers a hit, returns true if this hit destroyed the alien. */
  public boolean registerHit() {
    health--;
    hitFlashTimer = 0.12f;
    if (health <= 0) {
      alive = false;
      return true;
    }
    return false;
  }

  public boolean isElite() {
    return maxHealth > 1;
  }
}
