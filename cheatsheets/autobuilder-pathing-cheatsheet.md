# AutoBuilder pathing cheatsheet

## How a pathing function works

Example: `GoToCenter` in [AutoBuilder.java](../TeamCode/src/main/java/org/firstinspires/ftc/teamcode/auto/AutoBuilder.java).
A pathing function has 3 parts.

### 1. Config class: the default values

```java
public static class GoToCenter {
  public Pose endPose = CENTER;   // BLUE coordinates
}
```

- Put each value that an auto can change here.
- Write all poses in **blue** coordinates.

### 2. General function: no parameters

```java
public AutoBuilder goToCenter() {
  GoToCenter config = new GoToCenter();
  Pose facing180 = CENTER.withHeading(Math.PI);
  if (angleDistance(currentPose.heading(), Robot.toField(facing180).heading())
      < angleDistance(currentPose.heading(), Robot.toField(CENTER).heading())) {
    config.endPose = facing180;
  }
  return goToCenter(config);
}
```

- Make a default config.
- Change the config from the current state. Here: select the end heading that is nearer to the robot heading.
- `currentPose` is in **field** coordinates. To compare it with a blue pose, use `Robot.toField(bluePose)` first.
- Give the config to the specific function.

### 3. Specific function: takes the config, adds the command

```java
public AutoBuilder goToCenter(GoToCenter config) {
  Pose end = Robot.toField(config.endPose);
  return then(drive(line(currentPose, end).linear(currentPose, end)));
}
```

- Change blue poses to field poses with `Robot.toField()`.
- Make the path from `currentPose` to the end.
- `drive(path)` makes the follow command and records the path.
- `then(command)` adds the command, moves `currentPose` to the path end and returns the same `AutoBuilder`.

### 4. Use it in an auto

```java
// default
auto.goToCenter();

// "tweak": change one value for one auto
AutoBuilder.GoToCenter config = new AutoBuilder.GoToCenter();
config.endPose = new Pose(70.75, 70.75, Math.PI / 2);
auto.goToCenter(config);
```

### When the code runs

```text
start()                 createRoutine() runs ALL pathing functions -> list of commands
                        currentPose = PLANNED pose, not the real robot pose
loop()                  the scheduler runs the commands
optimizeAutoPaths       runs createRoutine() on the computer, for BLUE and RED
```

## Cheatsheet

### Template

```java
public static class ScoreSample {
  public Pose endPose = new Pose(20, 124, 3 * Math.PI / 4);  // blue
}

public AutoBuilder scoreSample() {
  ScoreSample config = new ScoreSample();
  // change config from currentPose / startPose here
  return scoreSample(config);
}

public AutoBuilder scoreSample(ScoreSample config) {
  return optimizedPath(config.endPose);  // takes BLUE. Do not use toField
}
```

### Coordinates

```java
Robot.toField(bluePose);   // blue -> field. RED: turns 180° around (70.75, 70.75)

currentPose;               // field. Planned end of the last path
startPose;                 // field. From startAt()

pose.withHeading(Math.PI); // new pose, same x and y
```

### Make a path

```java
import static com.pedropathing.api.Paths.*;

// all poses: FIELD coordinates
line(currentPose, end);                      // straight
curve(currentPose, control, end);            // Bézier: control pulls, robot does not touch it
through(currentPose, middle, end);           // curve that touches each pose
path(line(a, b), line(b, c));                // one path, more segments
```

### Optimize a path at build time

Call `.optimizedPath(bluePose)` after `.startAt(...)`. To avoid extra obstacles on one move, use `.optimizedPath(bluePose, blueObstacles)`. Supply both arguments in blue coordinates. The builder converts them for the selected alliance.

Set the robot dimensions and clearance in [WeaverConfig.java](../TeamCode/src/main/java/org/firstinspires/ftc/teamcode/utils/WeaverConfig.java). Add fixed obstacles in absolute field coordinates. The default field has no obstacles.

The debug build runs `./gradlew :TeamCode:optimizeAutoPaths` for both alliances. Sloth deployment also copies the path table. If the robot cannot find a matching entry, it logs a miss and uses the default Weaver route. Check the route in the viewer before running it.

### Heading on a path

```java
// always set one
.linear(currentPose, end);       // turn from start heading to end heading
.linear(currentPose, end, 0.5);  // ...finish the turn at 50 % of the path
.constant(end);                  // keep the end heading
.tangent();                      // face along the path
.reverseTangent();               // back along the path
.facingPoint(Robot.toField(target));  // face a field point
```

### Add to the auto

```java
then(drive(path));                       // follow a path
optimizedPath(blueEnd);                  // fastest path, found before the build
optimizedPath(blueEnd, Arrays.asList(    // ...also avoid these BLUE zones
    new PolygonZone(new Point(70.75, 70.75), 40.0, 6.0)));

then(waitMs(300));                       // no path: viewer reads the wait
then(armUp, 0.8);                        // no path: viewer uses 0.8 s

then(parallel(drive(path), armUp));      // path and mechanism together
then(deadline(drive(path), runIntake));  // path end stops the intake

return this;                             // only if the function adds nothing
```

### Call other pathing functions

```java
// same AutoBuilder: each call adds to the list and moves currentPose
public AutoBuilder cycle() {
  return goToCenter()
      .optimizedPath(new Pose(30, 110, Math.PI))
      .then(waitMs(200));
}
```

### Mistakes

```java
// follow() is not recorded: currentPose does not move, viewer has no path
then(follow(follower, path));             // wrong
then(drive(path));                        // use this

// double toField: RED turns 2 times = BLUE
optimizedPath(Robot.toField(blueEnd));    // wrong
optimizedPath(currentPose);               // wrong: currentPose is already field

// blue pose in a path: RED drives to the blue side
line(currentPose, config.endPose);        // wrong
line(currentPose, Robot.toField(config.endPose));

// sensor values at build time: the key is different on the robot
// robot logs "OptimizedPaths: miss" and drives the default Weaver route
optimizedPath(new Pose(vision.x(), 110, 0));  // wrong

// paths in conditional / lazy / loop are not found
// currentPose does not move, the next path starts at the wrong pose
then(conditional(test, drive(a), drive(b)));
// branch / match: counts ALL options. repeat: counts the path 1 time

// change a config in the auto, not the default in the class
AutoBuilder.CENTER = new Pose(...);       // wrong: changes ALL autos
```
