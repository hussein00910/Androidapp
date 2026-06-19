package com.fernandocejas.android10.sample.app.spaceinvaders;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Vibrator;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import com.fernandocejas.android10.sample.app.spaceinvaders.model.Alien;
import com.fernandocejas.android10.sample.app.spaceinvaders.model.Bullet;
import com.fernandocejas.android10.sample.app.spaceinvaders.model.Particle;
import com.fernandocejas.android10.sample.app.spaceinvaders.model.PowerUp;
import com.fernandocejas.android10.sample.app.spaceinvaders.model.Star;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Self-contained Space Invaders engine: owns the render thread, the touch input, the wave /
 * power-up / combo systems and all drawing. Kept as a single {@link SurfaceView} subclass
 * since update and draw logic in an Android game loop are tightly coupled by design.
 */
public class GameView extends SurfaceView implements SurfaceHolder.Callback {

  private static final float BASE_WIDTH = 400f;
  private static final long TARGET_FRAME_MS = 16L;

  private static final int ALIEN_ROWS = 5;
  private static final int ALIEN_COLS = 8;

  private static final float FIRE_COOLDOWN = 0.26f;
  private static final float RAPID_FIRE_COOLDOWN = 0.11f;
  private static final float PLAYER_BULLET_SPEED = 480f;
  private static final float ALIEN_BULLET_SPEED = 220f;
  private static final float POWERUP_DROP_CHANCE = 0.18f;
  private static final float COMBO_WINDOW = 1.6f;
  private static final float SHIELD_DURATION = 6f;
  private static final float RAPID_FIRE_DURATION = 7f;
  private static final float MULTI_SHOT_DURATION = 7f;

  private static final int WHITE = Color.WHITE;
  private static final int DARK = Color.rgb(20, 20, 30);
  private static final int GREEN = Color.rgb(0, 255, 100);
  private static final int RED = Color.rgb(255, 60, 60);
  private static final int YELLOW = Color.rgb(255, 255, 0);
  private static final int CYAN = Color.rgb(0, 220, 255);
  private static final int MAGENTA = Color.rgb(255, 0, 200);
  private static final int ORANGE = Color.rgb(255, 160, 0);
  private static final int GRAY = Color.rgb(150, 150, 150);
  private static final int[] ALIEN_COLORS = {RED, MAGENTA, ORANGE, CYAN, GREEN};

  private enum State { RUNNING, PAUSED, LEVEL_TRANSITION, GAME_OVER }

  private final SurfaceHolder holder;
  private final SoundEngine soundEngine = new SoundEngine();
  private final HighScoreStore highScoreStore;
  private final Vibrator vibrator;
  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint backgroundPaint = new Paint();
  private final Random random = new Random();

  private final List<Star> starsFar = new ArrayList<>();
  private final List<Star> starsNear = new ArrayList<>();
  private final List<Bullet> playerBullets = new ArrayList<>();
  private final List<Bullet> alienBullets = new ArrayList<>();
  private final List<Alien> aliens = new ArrayList<>();
  private final List<Particle> particles = new ArrayList<>();
  private final List<PowerUp> powerUps = new ArrayList<>();

  private GameThread gameThread;
  private int width;
  private int height;
  private float scale = 1f;
  private boolean initialized;
  private float totalTime;

  private float playerW;
  private float playerH;
  private volatile float playerX;
  private float playerY;
  private int lives;
  private int score;
  private int highScore;
  private int level;
  private boolean newHighScoreFlag;

  private float fireCooldownTimer;
  private float shieldTimer;
  private float rapidFireTimer;
  private float multiShotTimer;
  private int comboCount;
  private float comboTimer;
  private float comboMultiplierDisplay = 1f;

  private float alienDirX = 1f;
  private float alienBaseSpeed;
  private float alienShootTimer;
  private float alienShootInterval;

  private volatile boolean touchActive;
  private volatile boolean firing;
  private volatile State state = State.RUNNING;

  private float shakeTimer;
  private float shakeMagnitude;
  private float levelBannerTimer;
  private String levelBannerText = "";

  private RectF muteButtonRect;
  private RectF pauseButtonRect;

  public GameView(Context context) {
    super(context);
    holder = getHolder();
    holder.addCallback(this);
    setFocusable(true);
    highScoreStore = new HighScoreStore(context);
    highScore = highScoreStore.getHighScore();
    soundEngine.setMuted(highScoreStore.isMuted());
    vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
    textPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
  }

  // ----- SurfaceHolder.Callback -----

  @Override
  public void surfaceCreated(SurfaceHolder surfaceHolder) {
    // Real startup happens in surfaceChanged once we know the surface dimensions.
  }

  @Override
  public void surfaceChanged(SurfaceHolder surfaceHolder, int format, int w, int h) {
    width = w;
    height = h;
    if (!initialized) {
      setupDimensions();
      initialized = true;
    }
    startThread();
  }

  @Override
  public void surfaceDestroyed(SurfaceHolder surfaceHolder) {
    stopThread();
  }

  private void startThread() {
    if (gameThread == null || !gameThread.isAlive()) {
      gameThread = new GameThread();
      gameThread.setRunning(true);
      gameThread.start();
    }
  }

  private void stopThread() {
    if (gameThread == null) {
      return;
    }
    gameThread.setRunning(false);
    boolean retry = true;
    while (retry) {
      try {
        gameThread.join();
        retry = false;
      } catch (InterruptedException ignored) {
        // Keep trying to join cleanly.
      }
    }
    gameThread = null;
  }

  /** Called from the host Activity's onPause. */
  public void onActivityPause() {
    if (state == State.RUNNING) {
      state = State.PAUSED;
    }
  }

  /** Called from the host Activity's onDestroy. */
  public void release() {
    soundEngine.release();
  }

  // ----- Setup -----

  private void setupDimensions() {
    scale = width / BASE_WIDTH;
    playerW = 40 * scale;
    playerH = 30 * scale;
    playerY = height - 70 * scale;
    muteButtonRect = new RectF(width - 86 * scale, 8 * scale, width - 8 * scale, 42 * scale);
    pauseButtonRect = new RectF(8 * scale, 8 * scale, 78 * scale, 42 * scale);

    LinearGradient gradient = new LinearGradient(0, 0, 0, height,
        Color.rgb(8, 8, 22), Color.rgb(26, 18, 38), Shader.TileMode.CLAMP);
    backgroundPaint.setShader(gradient);

    createStars();
    resetGame();
  }

  private void createStars() {
    starsFar.clear();
    starsNear.clear();
    for (int i = 0; i < 35; i++) {
      starsFar.add(new Star(random.nextFloat() * width, random.nextFloat() * height,
          (10 + random.nextFloat() * 15) * scale, 1f * scale));
    }
    for (int i = 0; i < 20; i++) {
      starsNear.add(new Star(random.nextFloat() * width, random.nextFloat() * height,
          (30 + random.nextFloat() * 25) * scale, 1.8f * scale));
    }
  }

  private void resetGame() {
    playerX = width / 2f - playerW / 2f;
    lives = 3;
    score = 0;
    level = 1;
    fireCooldownTimer = 0;
    shieldTimer = 0;
    rapidFireTimer = 0;
    multiShotTimer = 0;
    comboCount = 0;
    comboTimer = 0;
    comboMultiplierDisplay = 1f;
    newHighScoreFlag = false;
    playerBullets.clear();
    alienBullets.clear();
    particles.clear();
    powerUps.clear();
    alienDirX = 1f;
    spawnWave();
    state = State.RUNNING;
  }

  private void spawnWave() {
    aliens.clear();
    alienShootTimer = 0;
    alienShootInterval = Math.max(0.35f, 1.1f - level * 0.07f);
    alienBaseSpeed = (40f + level * 6f) * scale;
    alienDirX = 1f;
    float alienW = 32 * scale;
    float alienH = 24 * scale;
    float padX = 8 * scale;
    float padY = 8 * scale;
    float totalW = ALIEN_COLS * (alienW + padX) - padX;
    float startX = (width - totalW) / 2f;
    float top = 60 * scale;
    float eliteChance = Math.min(0.35f, 0.05f * (level - 1));
    for (int r = 0; r < ALIEN_ROWS; r++) {
      for (int c = 0; c < ALIEN_COLS; c++) {
        float x = startX + c * (alienW + padX);
        float y = top + r * (alienH + padY);
        int maxHealth = random.nextFloat() < eliteChance ? 2 : 1;
        aliens.add(new Alien(x, y, alienW, alienH, r, maxHealth));
      }
    }
  }

  // ----- Touch input -----

  @Override
  public boolean onTouchEvent(MotionEvent event) {
    float x = event.getX();
    float y = event.getY();
    switch (event.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        handleTouchDown(x, y);
        return true;
      case MotionEvent.ACTION_MOVE:
        if (touchActive) {
          movePlayerTo(x);
        }
        return true;
      case MotionEvent.ACTION_UP:
      case MotionEvent.ACTION_CANCEL:
        touchActive = false;
        firing = false;
        return true;
      default:
        return super.onTouchEvent(event);
    }
  }

  private void handleTouchDown(float x, float y) {
    if (muteButtonRect != null && muteButtonRect.contains(x, y)) {
      boolean newMuted = !soundEngine.isMuted();
      soundEngine.setMuted(newMuted);
      highScoreStore.setMuted(newMuted);
      return;
    }
    if (pauseButtonRect != null && pauseButtonRect.contains(x, y)
        && (state == State.RUNNING || state == State.PAUSED)) {
      togglePause();
      return;
    }
    if (state == State.GAME_OVER) {
      resetGame();
      return;
    }
    if (state == State.PAUSED) {
      togglePause();
      return;
    }
    touchActive = true;
    firing = true;
    movePlayerTo(x);
    if (state == State.RUNNING && fireCooldownTimer <= 0) {
      fireCooldownTimer = rapidFireTimer > 0 ? RAPID_FIRE_COOLDOWN : FIRE_COOLDOWN;
      spawnPlayerBullets();
      soundEngine.playShoot();
    }
  }

  private void movePlayerTo(float x) {
    playerX = Math.max(0, Math.min(width - playerW, x - playerW / 2f));
  }

  private void togglePause() {
    if (state == State.RUNNING) {
      state = State.PAUSED;
    } else if (state == State.PAUSED) {
      state = State.RUNNING;
    }
    soundEngine.playUi();
  }

  private void vibrate(long ms) {
    if (vibrator != null && vibrator.hasVibrator()) {
      try {
        vibrator.vibrate(ms);
      } catch (RuntimeException ignored) {
        // Vibration is a nice-to-have; never let it break gameplay.
      }
    }
  }

  // ----- Update -----

  private void update(float dt) {
    totalTime += dt;
    updateStars(dt);
    updateParticles(dt);
    if (shakeTimer > 0) {
      shakeTimer = Math.max(0, shakeTimer - dt);
    }
    switch (state) {
      case RUNNING:
        updateGameplay(dt);
        break;
      case LEVEL_TRANSITION:
        levelBannerTimer -= dt;
        if (levelBannerTimer <= 0) {
          state = State.RUNNING;
        }
        break;
      case PAUSED:
      case GAME_OVER:
        break;
    }
  }

  private void updateStars(float dt) {
    for (Star s : starsFar) {
      s.y += s.speed * dt;
      if (s.y > height) {
        s.y = 0;
        s.x = random.nextFloat() * width;
      }
    }
    for (Star s : starsNear) {
      s.y += s.speed * dt;
      if (s.y > height) {
        s.y = 0;
        s.x = random.nextFloat() * width;
      }
    }
  }

  private void updateParticles(float dt) {
    Iterator<Particle> it = particles.iterator();
    while (it.hasNext()) {
      if (!it.next().update(dt)) {
        it.remove();
      }
    }
  }

  private void updateGameplay(float dt) {
    if (fireCooldownTimer > 0) {
      fireCooldownTimer -= dt;
    }
    shieldTimer = Math.max(0, shieldTimer - dt);
    rapidFireTimer = Math.max(0, rapidFireTimer - dt);
    multiShotTimer = Math.max(0, multiShotTimer - dt);
    if (comboTimer > 0) {
      comboTimer -= dt;
      if (comboTimer <= 0) {
        comboCount = 0;
        comboMultiplierDisplay = 1f;
      }
    }

    if (touchActive && firing && fireCooldownTimer <= 0) {
      fireCooldownTimer = rapidFireTimer > 0 ? RAPID_FIRE_COOLDOWN : FIRE_COOLDOWN;
      spawnPlayerBullets();
      soundEngine.playShoot();
    }

    Iterator<Bullet> bulletIterator = playerBullets.iterator();
    while (bulletIterator.hasNext()) {
      Bullet b = bulletIterator.next();
      b.update(dt);
      if (b.y + b.height < 0) {
        bulletIterator.remove();
      }
    }
    Iterator<Bullet> alienBulletIterator = alienBullets.iterator();
    while (alienBulletIterator.hasNext()) {
      Bullet b = alienBulletIterator.next();
      b.update(dt);
      if (b.y > height) {
        alienBulletIterator.remove();
      }
    }

    for (Bullet b : new ArrayList<>(playerBullets)) {
      for (Alien a : aliens) {
        if (!a.alive) {
          continue;
        }
        if (b.intersects(a.x, a.y, a.x + a.width, a.y + a.height)) {
          playerBullets.remove(b);
          soundEngine.playHit();
          if (a.registerHit()) {
            onAlienDestroyed(a);
          }
          break;
        }
      }
    }

    float pLeft = playerX;
    float pTop = playerY;
    float pRight = playerX + playerW;
    float pBottom = playerY + playerH;
    Iterator<Bullet> hitIterator = alienBullets.iterator();
    while (hitIterator.hasNext()) {
      Bullet b = hitIterator.next();
      if (b.intersects(pLeft, pTop, pRight, pBottom)) {
        hitIterator.remove();
        onPlayerHit();
        if (state != State.RUNNING) {
          return;
        }
      }
    }

    Iterator<PowerUp> powerUpIterator = powerUps.iterator();
    while (powerUpIterator.hasNext()) {
      PowerUp p = powerUpIterator.next();
      p.y += 90 * scale * dt;
      if (p.y > height) {
        powerUpIterator.remove();
        continue;
      }
      if (rectIntersects(p.x - p.size / 2, p.y - p.size / 2, p.x + p.size / 2, p.y + p.size / 2,
          pLeft, pTop, pRight, pBottom)) {
        applyPowerUp(p.type);
        powerUpIterator.remove();
      }
    }

    List<Alien> alive = aliveAliens();
    if (alive.isEmpty()) {
      startLevelTransition();
      return;
    }

    float speedMul = 1f + (1f - alive.size() / (float) (ALIEN_ROWS * ALIEN_COLS)) * 1.6f;
    float dx = alienBaseSpeed * speedMul * alienDirX * dt;
    for (Alien a : alive) {
      a.x += dx;
      a.hitFlashTimer = Math.max(0, a.hitFlashTimer - dt);
    }
    boolean flip = false;
    for (Alien a : alive) {
      if (a.x + a.width >= width - 5 * scale || a.x <= 5 * scale) {
        flip = true;
        break;
      }
    }
    if (flip) {
      alienDirX *= -1;
      for (Alien a : alive) {
        a.y += 18 * scale;
      }
    }
    boolean reachedPlayer = false;
    for (Alien a : alive) {
      if (a.y + a.height >= playerY) {
        reachedPlayer = true;
        break;
      }
    }
    if (reachedPlayer) {
      triggerGameOver();
      return;
    }

    alienShootTimer += dt;
    if (alienShootTimer >= alienShootInterval) {
      alienShootTimer = 0;
      Alien shooter = alive.get(random.nextInt(alive.size()));
      float bw = 4 * scale;
      float bh = 10 * scale;
      alienBullets.add(new Bullet(shooter.x + shooter.width / 2f - bw / 2f,
          shooter.y + shooter.height, bw, bh, ALIEN_BULLET_SPEED * scale, false));
    }
  }

  private List<Alien> aliveAliens() {
    List<Alien> list = new ArrayList<>();
    for (Alien a : aliens) {
      if (a.alive) {
        list.add(a);
      }
    }
    return list;
  }

  private void spawnPlayerBullets() {
    float bw = 4 * scale;
    float bh = 12 * scale;
    float cx = playerX + playerW / 2f - bw / 2f;
    float by = playerY - bh;
    playerBullets.add(new Bullet(cx, by, bw, bh, -PLAYER_BULLET_SPEED * scale, true));
    if (multiShotTimer > 0) {
      playerBullets.add(
          new Bullet(cx - 10 * scale, by + 4 * scale, bw, bh, -PLAYER_BULLET_SPEED * scale, true));
      playerBullets.add(
          new Bullet(cx + 10 * scale, by + 4 * scale, bw, bh, -PLAYER_BULLET_SPEED * scale, true));
    }
  }

  private void onAlienDestroyed(Alien a) {
    comboCount++;
    comboTimer = COMBO_WINDOW;
    comboMultiplierDisplay = 1f + Math.min(comboCount - 1, 3) * 0.5f;
    int basePoints = (ALIEN_ROWS - a.row) * 10;
    score += Math.round(basePoints * comboMultiplierDisplay);
    spawnExplosion(a.x + a.width / 2f, a.y + a.height / 2f, ALIEN_COLORS[a.row % ALIEN_COLORS.length]);
    soundEngine.playExplosion();
    vibrate(30);
    if (random.nextFloat() < POWERUP_DROP_CHANCE) {
      spawnPowerUp(a.x + a.width / 2f, a.y + a.height / 2f);
    }
  }

  private void spawnPowerUp(float x, float y) {
    PowerUp.Type type;
    float roll = random.nextFloat();
    if (roll < 0.12f) {
      type = PowerUp.Type.EXTRA_LIFE;
    } else if (roll < 0.42f) {
      type = PowerUp.Type.SHIELD;
    } else if (roll < 0.72f) {
      type = PowerUp.Type.RAPID_FIRE;
    } else {
      type = PowerUp.Type.MULTI_SHOT;
    }
    powerUps.add(new PowerUp(x, y, 18 * scale, type));
  }

  private void applyPowerUp(PowerUp.Type type) {
    soundEngine.playPowerUp();
    vibrate(20);
    switch (type) {
      case SHIELD:
        shieldTimer = SHIELD_DURATION;
        break;
      case RAPID_FIRE:
        rapidFireTimer = RAPID_FIRE_DURATION;
        break;
      case MULTI_SHOT:
        multiShotTimer = MULTI_SHOT_DURATION;
        break;
      case EXTRA_LIFE:
        lives++;
        break;
    }
  }

  private void onPlayerHit() {
    if (shieldTimer > 0) {
      spawnExplosion(playerX + playerW / 2f, playerY, CYAN);
      return;
    }
    lives--;
    shakeTimer = 0.3f;
    shakeMagnitude = 10 * scale;
    spawnExplosion(playerX + playerW / 2f, playerY + playerH / 2f, RED);
    soundEngine.playHit();
    vibrate(80);
    if (lives <= 0) {
      triggerGameOver();
    }
  }

  private void triggerGameOver() {
    state = State.GAME_OVER;
    spawnExplosion(playerX + playerW / 2f, playerY + playerH / 2f, ORANGE);
    shakeTimer = 0.4f;
    shakeMagnitude = 14 * scale;
    soundEngine.playGameOver();
    newHighScoreFlag = highScoreStore.submitScore(score);
    highScore = Math.max(highScore, score);
  }

  private void startLevelTransition() {
    level++;
    levelBannerTimer = 1.6f;
    levelBannerText = "LEVEL " + level;
    state = State.LEVEL_TRANSITION;
    soundEngine.playLevelUp();
    spawnWave();
  }

  private void spawnExplosion(float x, float y, int baseColor) {
    int count = 14;
    for (int i = 0; i < count; i++) {
      float angle = (float) (random.nextFloat() * Math.PI * 2);
      float speed = (40 + random.nextFloat() * 140) * scale;
      float vx = (float) Math.cos(angle) * speed;
      float vy = (float) Math.sin(angle) * speed;
      int color = random.nextBoolean() ? baseColor : YELLOW;
      float size = (2 + random.nextFloat() * 3) * scale;
      float life = 0.4f + random.nextFloat() * 0.4f;
      particles.add(new Particle(x, y, vx, vy, life, color, size));
    }
  }

  private static boolean rectIntersects(float l1, float t1, float r1, float b1,
      float l2, float t2, float r2, float b2) {
    return l1 < r2 && r1 > l2 && t1 < b2 && b1 > t2;
  }

  // ----- Draw -----

  private void draw(Canvas canvas) {
    canvas.drawRect(0, 0, width, height, backgroundPaint);

    canvas.save();
    if (shakeTimer > 0) {
      float ox = (random.nextFloat() * 2 - 1) * shakeMagnitude;
      float oy = (random.nextFloat() * 2 - 1) * shakeMagnitude;
      canvas.translate(ox, oy);
    }
    drawStars(canvas);
    drawAliens(canvas);
    drawPowerUps(canvas);
    drawBullets(canvas);
    drawPlayer(canvas);
    drawParticles(canvas);
    canvas.restore();

    drawHud(canvas);

    switch (state) {
      case PAUSED:
        drawOverlay(canvas, "PAUSED", "Tap to resume", GRAY);
        break;
      case LEVEL_TRANSITION:
        drawLevelBanner(canvas);
        break;
      case GAME_OVER:
        drawGameOverOverlay(canvas);
        break;
      case RUNNING:
        break;
    }
  }

  private void drawStars(Canvas canvas) {
    for (Star s : starsFar) {
      drawStar(canvas, s, 120);
    }
    for (Star s : starsNear) {
      drawStar(canvas, s, 220);
    }
  }

  private void drawStar(Canvas canvas, Star s, int baseAlpha) {
    float twinkle = (float) (Math.sin(totalTime * 3 + s.twinklePhase) * 0.5 + 0.5);
    int alpha = Math.min(255, (int) (baseAlpha + twinkle * 60));
    paint.setStyle(Paint.Style.FILL);
    paint.setColor(Color.argb(alpha, 160, 170, 210));
    canvas.drawCircle(s.x, s.y, s.radius, paint);
  }

  private void drawAliens(Canvas canvas) {
    for (Alien a : aliens) {
      if (!a.alive) {
        continue;
      }
      float bob = (float) Math.sin(totalTime * 2.2 + a.animPhase) * 2f * scale;
      RectF r = new RectF(a.x, a.y + bob, a.x + a.width, a.y + bob + a.height);
      int color = a.hitFlashTimer > 0 ? WHITE : ALIEN_COLORS[a.row % ALIEN_COLORS.length];
      paint.setStyle(Paint.Style.FILL);
      paint.setColor(color);
      canvas.drawRoundRect(r, 6 * scale, 6 * scale, paint);
      if (a.isElite()) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2 * scale);
        paint.setColor(WHITE);
        canvas.drawRoundRect(r, 6 * scale, 6 * scale, paint);
      }
      float ex1 = r.left + r.width() / 3f;
      float ex2 = r.left + 2 * r.width() / 3f;
      float ey = r.top + r.height() / 3f;
      paint.setStyle(Paint.Style.FILL);
      paint.setColor(WHITE);
      canvas.drawCircle(ex1, ey, 3 * scale, paint);
      canvas.drawCircle(ex2, ey, 3 * scale, paint);
      paint.setColor(DARK);
      canvas.drawCircle(ex1, ey, 1 * scale, paint);
      canvas.drawCircle(ex2, ey, 1 * scale, paint);
    }
  }

  private void drawPowerUps(Canvas canvas) {
    for (PowerUp p : powerUps) {
      int color;
      String label;
      switch (p.type) {
        case SHIELD:
          color = CYAN;
          label = "S";
          break;
        case RAPID_FIRE:
          color = ORANGE;
          label = "R";
          break;
        case MULTI_SHOT:
          color = MAGENTA;
          label = "M";
          break;
        default:
          color = GREEN;
          label = "+";
          break;
      }
      paint.setStyle(Paint.Style.FILL);
      paint.setColor(color);
      canvas.drawCircle(p.x, p.y, p.size / 2f, paint);
      textPaint.setTextAlign(Paint.Align.CENTER);
      textPaint.setColor(DARK);
      textPaint.setTextSize(p.size * 0.8f);
      canvas.drawText(label, p.x, p.y + p.size * 0.3f, textPaint);
    }
  }

  private void drawBullets(Canvas canvas) {
    paint.setStyle(Paint.Style.FILL);
    for (Bullet b : playerBullets) {
      paint.setColor(YELLOW);
      canvas.drawRoundRect(new RectF(b.x, b.y, b.x + b.width, b.y + b.height), 2 * scale, 2 * scale,
          paint);
    }
    for (Bullet b : alienBullets) {
      paint.setColor(RED);
      canvas.drawRoundRect(new RectF(b.x, b.y, b.x + b.width, b.y + b.height), 2 * scale, 2 * scale,
          paint);
    }
  }

  private void drawPlayer(Canvas canvas) {
    if (state == State.GAME_OVER) {
      return;
    }
    float flicker = (float) (Math.sin(totalTime * 20) * 0.5 + 0.5);
    float cx = playerX + playerW / 2f;

    Path flame = new Path();
    flame.moveTo(cx - 6 * scale, playerY + playerH);
    flame.lineTo(cx, playerY + playerH + (10 + flicker * 6) * scale);
    flame.lineTo(cx + 6 * scale, playerY + playerH);
    flame.close();
    paint.setStyle(Paint.Style.FILL);
    paint.setColor(Color.argb(200, 255, (int) (140 + flicker * 80), 40));
    canvas.drawPath(flame, paint);

    Path ship = new Path();
    ship.moveTo(cx, playerY);
    ship.lineTo(playerX, playerY + playerH);
    ship.lineTo(playerX + playerW, playerY + playerH);
    ship.close();
    paint.setColor(GREEN);
    canvas.drawPath(ship, paint);
    paint.setStyle(Paint.Style.STROKE);
    paint.setStrokeWidth(2 * scale);
    paint.setColor(Color.rgb(0, 180, 80));
    canvas.drawPath(ship, paint);

    paint.setStyle(Paint.Style.FILL);
    paint.setColor(CYAN);
    canvas.drawCircle(cx, playerY + playerH / 2f + 4 * scale, 5 * scale, paint);

    if (shieldTimer > 0) {
      float shieldAlpha = (float) (Math.sin(totalTime * 6) * 0.2 + 0.5);
      paint.setStyle(Paint.Style.STROKE);
      paint.setStrokeWidth(3 * scale);
      paint.setColor(Color.argb((int) (shieldAlpha * 180), 0, 220, 255));
      canvas.drawCircle(cx, playerY + playerH / 2f, playerW * 0.85f, paint);
    }
  }

  private void drawParticles(Canvas canvas) {
    paint.setStyle(Paint.Style.FILL);
    for (Particle p : particles) {
      float ratio = p.lifeRatio();
      paint.setColor(p.color);
      paint.setAlpha((int) (ratio * 255));
      canvas.drawCircle(p.x, p.y, p.size * ratio + 0.5f * scale, paint);
    }
    paint.setAlpha(255);
  }

  private void drawHud(Canvas canvas) {
    textPaint.setTextAlign(Paint.Align.LEFT);
    textPaint.setColor(WHITE);
    textPaint.setTextSize(16 * scale);
    canvas.drawText("Score: " + score, 90 * scale, 26 * scale, textPaint);
    canvas.drawText("Best: " + Math.max(highScore, score), 90 * scale, 46 * scale, textPaint);
    canvas.drawText("Lvl " + level, 90 * scale, 66 * scale, textPaint);

    if (comboMultiplierDisplay > 1f) {
      textPaint.setColor(YELLOW);
      canvas.drawText(String.format(Locale.US, "x%.1f combo", comboMultiplierDisplay),
          90 * scale, 86 * scale, textPaint);
    }

    paint.setStyle(Paint.Style.FILL);
    for (int i = 0; i < lives; i++) {
      float lx = width - 40 * scale - i * 22 * scale;
      float ly = 56 * scale;
      Path p = new Path();
      p.moveTo(lx, ly);
      p.lineTo(lx - 7 * scale, ly + 12 * scale);
      p.lineTo(lx + 7 * scale, ly + 12 * scale);
      p.close();
      paint.setColor(GREEN);
      canvas.drawPath(p, paint);
    }

    drawButton(canvas, pauseButtonRect, state == State.PAUSED ? "RESUME" : "PAUSE");
    drawButton(canvas, muteButtonRect, soundEngine.isMuted() ? "SND OFF" : "SND ON");
  }

  private void drawButton(Canvas canvas, RectF rect, String label) {
    paint.setStyle(Paint.Style.FILL);
    paint.setColor(Color.argb(160, 40, 40, 55));
    canvas.drawRoundRect(rect, 8 * scale, 8 * scale, paint);
    paint.setStyle(Paint.Style.STROKE);
    paint.setStrokeWidth(1.5f * scale);
    paint.setColor(GRAY);
    canvas.drawRoundRect(rect, 8 * scale, 8 * scale, paint);
    textPaint.setTextAlign(Paint.Align.CENTER);
    textPaint.setColor(WHITE);
    textPaint.setTextSize(11 * scale);
    canvas.drawText(label, rect.centerX(), rect.centerY() + 4 * scale, textPaint);
  }

  private void drawOverlay(Canvas canvas, String title, String subtitle, int titleColor) {
    paint.setStyle(Paint.Style.FILL);
    paint.setColor(Color.argb(150, 0, 0, 0));
    canvas.drawRect(0, 0, width, height, paint);
    textPaint.setTextAlign(Paint.Align.CENTER);
    textPaint.setColor(titleColor);
    textPaint.setTextSize(34 * scale);
    canvas.drawText(title, width / 2f, height / 2f - 10 * scale, textPaint);
    textPaint.setColor(GRAY);
    textPaint.setTextSize(16 * scale);
    canvas.drawText(subtitle, width / 2f, height / 2f + 30 * scale, textPaint);
  }

  private void drawLevelBanner(Canvas canvas) {
    paint.setStyle(Paint.Style.FILL);
    paint.setColor(Color.argb((int) (120 * Math.min(1f, levelBannerTimer)), 0, 0, 0));
    canvas.drawRect(0, 0, width, height, paint);
    textPaint.setTextAlign(Paint.Align.CENTER);
    textPaint.setColor(YELLOW);
    textPaint.setTextSize(30 * scale);
    canvas.drawText(levelBannerText, width / 2f, height / 2f, textPaint);
  }

  private void drawGameOverOverlay(Canvas canvas) {
    paint.setStyle(Paint.Style.FILL);
    paint.setColor(Color.argb(160, 0, 0, 0));
    canvas.drawRect(0, 0, width, height, paint);
    textPaint.setTextAlign(Paint.Align.CENTER);
    textPaint.setColor(RED);
    textPaint.setTextSize(40 * scale);
    canvas.drawText("GAME OVER", width / 2f, height / 2f - 30 * scale, textPaint);
    textPaint.setColor(WHITE);
    textPaint.setTextSize(22 * scale);
    canvas.drawText("Score: " + score, width / 2f, height / 2f + 10 * scale, textPaint);
    if (newHighScoreFlag) {
      textPaint.setColor(YELLOW);
      textPaint.setTextSize(18 * scale);
      canvas.drawText("NEW HIGH SCORE!", width / 2f, height / 2f + 38 * scale, textPaint);
    } else {
      textPaint.setColor(GRAY);
      textPaint.setTextSize(16 * scale);
      canvas.drawText("Best: " + highScore, width / 2f, height / 2f + 38 * scale, textPaint);
    }
    textPaint.setColor(GRAY);
    textPaint.setTextSize(16 * scale);
    canvas.drawText("Tap to play again", width / 2f, height / 2f + 70 * scale, textPaint);
  }

  // ----- Game loop thread -----

  private class GameThread extends Thread {
    private volatile boolean running;

    void setRunning(boolean running) {
      this.running = running;
    }

    @Override
    public void run() {
      long lastTime = System.nanoTime();
      while (running) {
        if (!holder.getSurface().isValid()) {
          continue;
        }
        long now = System.nanoTime();
        float deltaSeconds = Math.min((now - lastTime) / 1_000_000_000f, 0.05f);
        lastTime = now;

        update(deltaSeconds);

        Canvas canvas = null;
        try {
          canvas = holder.lockCanvas();
          if (canvas != null) {
            draw(canvas);
          }
        } finally {
          if (canvas != null) {
            holder.unlockCanvasAndPost(canvas);
          }
        }

        long frameMillis = (System.nanoTime() - now) / 1_000_000;
        long sleepTime = TARGET_FRAME_MS - frameMillis;
        if (sleepTime > 0) {
          try {
            Thread.sleep(sleepTime);
          } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
          }
        }
      }
    }
  }
}
