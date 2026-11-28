package io.github.vaclavlohr.lumenmaze;

import java.util.Arrays;
import java.util.Random;

final class MazeGame {
    enum State { INTRO, RUNNING, PAUSED, LIFE_LOST, LEVEL_CLEAR, GAME_OVER, WON }

    enum Direction {
        UP(0, -1, -90), RIGHT(1, 0, 0), DOWN(0, 1, 90), LEFT(-1, 0, 180);

        final int dx;
        final int dy;
        final int angle;

        Direction(int dx, int dy, int angle) {
            this.dx = dx;
            this.dy = dy;
            this.angle = angle;
        }

        Direction opposite() {
            return DIRECTIONS[(ordinal() + 2) % DIRECTIONS.length];
        }
    }

    private static final Direction[] DIRECTIONS = Direction.values();
    private static final int COLS = MazeBoards.COLS;
    private static final int ROWS = MazeBoards.ROWS;
    private static final int CELLS = COLS * ROWS;
    private static final int INITIAL_LIVES = 3;
    static final float POWER_DURATION = 6f;
    private static final float PLAYER_SPEED = 5.5f;
    private static final float COLLISION_DISTANCE = 0.53f;

    static class Mover {
        int cell;
        int next;
        float progress;
        Direction facing;

        void place(int at, Direction direction) {
            cell = at;
            next = at;
            progress = 0;
            facing = direction;
        }

        float x() {
            return cell % COLS + (next % COLS - cell % COLS) * progress;
        }

        float y() {
            return cell / COLS + (next / COLS - cell / COLS) * progress;
        }

        boolean atCenter() {
            return cell == next;
        }

        void depart(int destination, Direction direction) {
            next = destination;
            facing = direction;
        }

        boolean advance(float distance) {
            if (atCenter()) {
                return false;
            }
            progress += distance;
            if (progress < 1f) {
                return false;
            }
            cell = next;
            progress = 0;
            return true;
        }

        void reverse() {
            int previous = cell;
            cell = next;
            next = previous;
            progress = 1f - progress;
            facing = facing.opposite();
        }
    }

    static final class Drone extends Mover {
        int home;
        float launchDelay;
        boolean disabled;
    }

    final Mover player = new Mover();
    final Drone[] drones = {new Drone(), new Drone(), new Drone()};
    private final Random random;
    private final char[] tiles = new char[CELLS];
    private final int[] distance = new int[CELLS];
    private final int[] queue = new int[CELLS];

    State state = State.INTRO;
    int level;
    int score;
    int best;
    int lives;
    int remaining;
    float power;
    float elapsed;
    private int playerHome;
    private Direction desired;
    private boolean hasMoved;

    MazeGame(int best, Random random) {
        this.best = best;
        this.random = random;
        lives = INITIAL_LIVES;
        loadLevel();
    }

    char tile(int x, int y) {
        return tiles[y * COLS + x];
    }

    void action() {
        switch (state) {
            case INTRO, GAME_OVER, WON -> {
                level = 0;
                score = 0;
                lives = INITIAL_LIVES;
                loadLevel();
                state = State.RUNNING;
            }
            case PAUSED -> state = State.RUNNING;
            case LIFE_LOST -> {
                resetPositions();
                state = State.RUNNING;
            }
            case LEVEL_CLEAR -> {
                level++;
                loadLevel();
                state = State.RUNNING;
            }
            case RUNNING -> state = State.PAUSED;
        }
    }

    void pause() {
        if (state == State.RUNNING) {
            state = State.PAUSED;
        }
    }

    void steer(Direction direction) {
        if (state != State.RUNNING) {
            return;
        }
        desired = direction;
        if (!player.atCenter() && direction == player.facing.opposite()) {
            player.reverse();
        }
    }

    void tick(float delta) {
        if (state != State.RUNNING) {
            return;
        }
        advancePlayer(delta);
        if (!hasMoved) {
            return;
        }
        elapsed += delta;
        advancePower(delta);
        if (remaining == 0) {
            state = level + 1 == MazeBoards.LEVELS.length ? State.WON : State.LEVEL_CLEAR;
            return;
        }
        for (int index = 0; index < drones.length; index++) {
            Drone drone = drones[index];
            if (drone.disabled) {
                continue;
            }
            if (drone.launchDelay > 0f) {
                drone.launchDelay -= delta;
                continue;
            }
            advanceDrone(drone, index, delta);
            float dx = player.x() - drone.x();
            float dy = player.y() - drone.y();
            if (dx * dx + dy * dy < COLLISION_DISTANCE * COLLISION_DISTANCE) {
                if (power > 0f) {
                    addScore(200);
                    drone.disabled = true;
                    drone.place(drone.home, Direction.LEFT);
                } else {
                    lives--;
                    state = lives > 0 ? State.LIFE_LOST : State.GAME_OVER;
                    return;
                }
            }
        }
    }

    private void loadLevel() {
        String[] map = MazeBoards.LEVELS[level];
        remaining = 0;
        for (int y = 0; y < ROWS; y++) {
            for (int x = 0; x < COLS; x++) {
                int cell = y * COLS + x;
                char tile = map[y].charAt(x);
                switch (tile) {
                    case 'S' -> playerHome = cell;
                    case 'A', 'B', 'C' -> drones[tile - 'A'].home = cell;
                    case '.', '*' -> remaining++;
                    default -> { }
                }
                tiles[cell] = tile;
            }
        }
        resetPositions();
    }

    private void resetPositions() {
        player.place(playerHome, Direction.UP);
        desired = null;
        hasMoved = false;
        power = 0f;
        elapsed = 0f;
        for (int index = 0; index < drones.length; index++) {
            Drone drone = drones[index];
            drone.place(drone.home, Direction.LEFT);
            drone.disabled = false;
            drone.launchDelay = 0.65f + index * 0.55f;
        }
    }

    private void advancePlayer(float delta) {
        if (player.atCenter() && desired != null) {
            int destination = neighbor(player.cell, desired);
            if (destination >= 0) {
                player.depart(destination, desired);
            } else if (hasMoved) {
                destination = neighbor(player.cell, player.facing);
                if (destination >= 0) {
                    player.depart(destination, player.facing);
                }
            }
        }
        hasMoved |= !player.atCenter();
        if (!player.advance(PLAYER_SPEED * delta)) {
            return;
        }
        char tile = tiles[player.cell];
        if (tile == '.' || tile == '*') {
            remaining--;
            tiles[player.cell] = ' ';
            addScore(tile == '*' ? 50 : 10);
            if (tile == '*') {
                power = POWER_DURATION;
            }
        }
    }

    private void advancePower(float delta) {
        if (power <= 0f) {
            return;
        }
        power = Math.max(0f, power - delta);
        if (power == 0f) {
            for (Drone drone : drones) {
                if (drone.disabled) {
                    drone.disabled = false;
                    drone.launchDelay = 0.8f;
                }
            }
        }
    }

    private void addScore(int points) {
        score += points;
        best = Math.max(best, score);
    }

    private void advanceDrone(Drone drone, int index, float delta) {
        if (drone.atCenter()) {
            boolean fleeing = power > 0f;
            int playerPosition = player.progress > 0.5f ? player.next : player.cell;
            int target = fleeing ? playerPosition : droneTarget(index, playerPosition);
            fillDistances(target);

            Direction reverse = drone.facing.opposite();
            Direction choice = reverse;
            int bestCost = Integer.MAX_VALUE;
            int offset = random.nextInt(DIRECTIONS.length);
            for (int step = 0; step < DIRECTIONS.length; step++) {
                Direction direction = DIRECTIONS[(offset + step) % DIRECTIONS.length];
                int next = neighbor(drone.cell, direction);
                if (next < 0 || direction == reverse) {
                    continue;
                }
                int cost = fleeing ? -distance[next] : distance[next];
                if (cost < bestCost) {
                    bestCost = cost;
                    choice = direction;
                }
            }
            int destination = neighbor(drone.cell, choice);
            if (destination >= 0) {
                drone.depart(destination, choice);
            }
        }
        float speed = power > 0f ? 2.8f : 3.75f + index * 0.16f + level * 0.45f;
        drone.advance(speed * delta);
    }

    private int droneTarget(int index, int playerPosition) {
        if (index == 1) {
            int ahead = playerPosition;
            for (int lookAhead = 0; lookAhead < 3; lookAhead++) {
                int next = neighbor(ahead, player.facing);
                if (next < 0) {
                    break;
                }
                ahead = next;
            }
            return ahead;
        }
        if (index == 2 && elapsed % 9f < 3.5f) {
            return drones[((int) (elapsed / 9f)) % drones.length].home;
        }
        return playerPosition;
    }

    private void fillDistances(int target) {
        Arrays.fill(distance, Integer.MAX_VALUE);
        distance[target] = 0;
        queue[0] = target;
        int count = 1;
        for (int index = 0; index < count; index++) {
            int cell = queue[index];
            for (Direction direction : DIRECTIONS) {
                int next = neighbor(cell, direction);
                if (next >= 0 && distance[next] == Integer.MAX_VALUE) {
                    distance[next] = distance[cell] + 1;
                    queue[count++] = next;
                }
            }
        }
    }

    private int neighbor(int cell, Direction direction) {
        int x = cell % COLS + direction.dx;
        int y = cell / COLS + direction.dy;
        if (x < 0 || x >= COLS || y < 0 || y >= ROWS || tiles[y * COLS + x] == '#') {
            return -1;
        }
        return y * COLS + x;
    }
}
