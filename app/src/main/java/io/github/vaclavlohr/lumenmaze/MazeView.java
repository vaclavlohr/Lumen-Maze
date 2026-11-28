package io.github.vaclavlohr.lumenmaze;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

@SuppressLint("ViewConstructor")
final class MazeView extends View {
    private static final int COLS = MazeBoards.COLS;
    private static final int ROWS = MazeBoards.ROWS;
    private static final int SURFACE = 0xff0b1216;
    private static final int WALL = 0xff20383d;
    private static final int WALL_EDGE = 0xff36585c;
    private static final int WALL_HIGHLIGHT = 0xff466e71;
    private static final int MINT = 0xff96f9d8;
    private static final int CRYSTAL = 0xfffcad7d;
    private static final int POWER_BLUE = 0xff93c5ff;
    private static final int[] DRONE_COLORS = {0xffff7a9b, 0xffc4a7ff, 0xffffc568};

    private final MazeGame game;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();
    private final float touchDistance;
    private float touchX;
    private float touchY;
    private int pointer = -1;

    MazeView(Context context, MazeGame game) {
        super(context);
        this.game = game;
        touchDistance = Math.max(ViewConfiguration.get(context).getScaledTouchSlop(),
                14f * getResources().getDisplayMetrics().density);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float margin = 8f * getResources().getDisplayMetrics().density;
        float tile = Math.min((getWidth() - margin * 2f) / COLS,
                (getHeight() - margin * 2f) / ROWS);
        if (tile <= 0f) {
            return;
        }
        canvas.save();
        canvas.translate((getWidth() - tile * COLS) / 2f, (getHeight() - tile * ROWS) / 2f);
        canvas.scale(tile, tile);

        setColor(SURFACE);
        rect.set(-0.18f, -0.18f, COLS + 0.18f, ROWS + 0.18f);
        canvas.drawRoundRect(rect, 0.64f, 0.64f, paint);
        setColor(WALL_EDGE);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.045f);
        canvas.drawRoundRect(rect, 0.64f, 0.64f, paint);

        for (int row = 0; row < ROWS; row++) {
            for (int column = 0; column < COLS; column++) {
                drawTile(canvas, column, row);
            }
        }

        if (game.power > 0f) {
            setColor(0xff28353c);
            rect.set(0.38f, ROWS - 0.3f, COLS - 0.38f, ROWS - 0.19f);
            canvas.drawRoundRect(rect, 0.055f, 0.055f, paint);
            rect.right = rect.left + rect.width() * (game.power / MazeGame.POWER_DURATION);
            setColor(CRYSTAL);
            canvas.drawRoundRect(rect, 0.055f, 0.055f, paint);
        }

        for (int index = 0; index < game.drones.length; index++) {
            drawDrone(canvas, game.drones[index], DRONE_COLORS[index]);
        }
        drawPlayer(canvas);
        canvas.restore();
    }

    private void drawTile(Canvas canvas, int x, int y) {
        char tile = game.tile(x, y);
        float cx = x + 0.5f;
        float cy = y + 0.5f;
        switch (tile) {
            case '#' -> drawWall(canvas, x, y);
            case '.' -> {
                setColor(0xffb4cabd);
                canvas.drawCircle(cx, cy, 0.084f, paint);
            }
            case '*' -> {
                float pulse = (float) Math.sin(game.elapsed * 6f + x + y);
                setColor(0x33fcad7d);
                canvas.drawCircle(cx, cy, 0.35f + pulse * 0.05f, paint);
                setColor(CRYSTAL);
                path.rewind();
                path.moveTo(cx, cy - 0.25f);
                path.lineTo(cx + 0.19f, cy);
                path.lineTo(cx, cy + 0.25f);
                path.lineTo(cx - 0.19f, cy);
                path.close();
                canvas.drawPath(path, paint);
                setColor(0xffffe6c9);
                canvas.drawCircle(cx, cy, 0.065f, paint);
            }
            default -> { }
        }
    }

    private void drawWall(Canvas canvas, int x, int y) {
        float left = x + (wallAt(x - 1, y) ? 0f : 0.11f);
        float right = x + (wallAt(x + 1, y) ? 1f : 0.89f);
        float top = y + (wallAt(x, y - 1) ? 0f : 0.11f);
        float bottom = y + (wallAt(x, y + 1) ? 1f : 0.89f);
        setColor(WALL_EDGE);
        rect.set(left, top, right, bottom);
        canvas.drawRoundRect(rect, 0.16f, 0.16f, paint);
        setColor(WALL);
        rect.inset(0.045f, 0.045f);
        canvas.drawRoundRect(rect, 0.13f, 0.13f, paint);
        setColor(WALL_HIGHLIGHT);
        canvas.drawCircle(x + 0.5f, y + 0.5f, 0.033f, paint);
    }

    private boolean wallAt(int x, int y) {
        return x >= 0 && x < COLS && y >= 0 && y < ROWS && game.tile(x, y) == '#';
    }

    private void drawPlayer(Canvas canvas) {
        MazeGame.Mover player = game.player;
        canvas.save();
        canvas.translate(player.x() + 0.5f, player.y() + 0.5f);
        canvas.rotate(player.facing.angle);
        setColor(game.power > 0f ? 0x60fcad7d : 0x3896f9d8);
        canvas.drawCircle(0f, 0f, 0.48f, paint);
        if (!player.atCenter()) {
            setColor(CRYSTAL);
            float length = 0.39f + 0.07f * (float) Math.sin(game.elapsed * 38f);
            rect.set(-length, -0.067f, -0.17f, 0.067f);
            canvas.drawOval(rect, paint);
        }
        setColor(MINT);
        path.rewind();
        path.moveTo(0.36f, 0f);
        path.lineTo(-0.24f, -0.29f);
        path.lineTo(-0.14f, 0f);
        path.lineTo(-0.24f, 0.29f);
        path.close();
        canvas.drawPath(path, paint);
        setColor(0xff1e5450);
        canvas.drawCircle(0.055f, 0f, 0.085f, paint);
        canvas.restore();
    }

    private void drawDrone(Canvas canvas, MazeGame.Drone drone, int color) {
        float x = drone.x() + 0.5f;
        float y = drone.y() + 0.5f;
        boolean flashing = game.power < 1.5f && ((int) (game.power * 9f)) % 2 == 0;
        if (drone.disabled) {
            color = 0xff425660;
        } else if (game.power > 0f) {
            color = flashing ? 0xffe9effc : POWER_BLUE;
        }
        setColor(color);
        path.rewind();
        path.moveTo(x, y - 0.36f);
        path.lineTo(x + 0.3f, y - 0.17f);
        path.lineTo(x + 0.3f, y + 0.17f);
        path.lineTo(x, y + 0.36f);
        path.lineTo(x - 0.3f, y + 0.17f);
        path.lineTo(x - 0.3f, y - 0.17f);
        path.close();
        canvas.drawPath(path, paint);
        setColor(SURFACE);
        canvas.drawCircle(x, y, 0.155f, paint);
        setColor(drone.disabled ? 0xff425660 : Color.WHITE);
        canvas.drawCircle(x + drone.facing.dx * 0.045f, y + drone.facing.dy * 0.045f,
                0.066f, paint);
    }

    private void setColor(int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (game.state != MazeGame.State.RUNNING) {
            pointer = -1;
            return false;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                pointer = event.getPointerId(0);
                touchX = event.getX();
                touchY = event.getY();
                return true;
            }
            case MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                int index = event.findPointerIndex(pointer);
                if (index >= 0) {
                    float dx = event.getX(index) - touchX;
                    float dy = event.getY(index) - touchY;
                    if (Math.max(Math.abs(dx), Math.abs(dy)) >= touchDistance) {
                        if (Math.abs(dx) > Math.abs(dy)) {
                            game.steer(dx > 0 ? MazeGame.Direction.RIGHT : MazeGame.Direction.LEFT);
                        } else {
                            game.steer(dy > 0 ? MazeGame.Direction.DOWN : MazeGame.Direction.UP);
                        }
                        touchX = event.getX(index);
                        touchY = event.getY(index);
                    }
                }
                if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                    pointer = -1;
                    performClick();
                }
                return true;
            }
            case MotionEvent.ACTION_POINTER_UP -> {
                if (event.getPointerId(event.getActionIndex()) == pointer) {
                    pointer = -1;
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL -> {
                pointer = -1;
                return true;
            }
            default -> { return true; }
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }
}
