# Ivy 1.1.1 cheatsheet

## Run a command

```java
import static com.pedropathing.ivy.commands.Commands.*;
import static com.pedropathing.ivy.groups.Groups.*;
import static com.pedropathing.ivy.pedro.PedroCommands.*;

// Auto: AutoOpMode runs the scheduler
auto.then(command);

// TeleOp: put this in onLoop(). TeleOpMode runs the scheduler
if (gamepad1.aWasPressed()) Scheduler.schedule(command);
```

## Make a command

```java
// one action, finishes immediately
Command openClaw = instant(() -> claw.setPosition(0.7));

Command armUp = Command.build()
    // one time, at the start
    .setStart(() -> claw.setPosition(0.2))
    // each loop. Do not use sleep() or a while loop
    .setExecute(() -> arm.setPower(0.002 * (800 - arm.getCurrentPosition())))
    // true = finished. Without setDone, it never finishes
    .setDone(() -> arm.getCurrentPosition() >= 790)
    // cleanup. condition: NATURALLY, INTERRUPTED or SUSPENDED
    // can run two times, or without setStart (in groups)
    .setEnd(condition -> arm.setPower(0))
    // one user at a time. A second requiring() replaces this list
    .requiring(arm, claw);

// order alone:      start, execute, done
// order in a group: start, done, execute
```

## Built-in commands

```java
Command set = instant(() -> claw.setPosition(0.7));   // finishes immediately
Command pause = waitMs(300);                          // after 300 ms
Command touch = waitUntil(sensor::isPressed);         // when true
Command spin = infinite(() -> intake.setPower(1));    // never
Command stop = onInterrupt(() -> intake.setPower(0)); // never; action runs when ended
Command nothing = Command.NOOP;                       // never. Not a "skip"
Command drive = follow(follower, path);               // at the path end
Command stay = hold(follower);                        // immediately

// repo command: mechanism, target, maxVel, mode, margin
// setters return a NEW command: use the result
// with a custom controller, power is 0 at the end
Command move = new MechanismCommand(
    mechanism, 160, 180, MechanismCommand.Mode.GO_TO, 1.8);
```

## Combine commands

```java
sequential(a, b);   // a, then b
parallel(a, b);     // together, waits for all
race(a, b);         // first finish interrupts the others
deadline(lead, b);  // lead finish interrupts the others
repeat(a, 3);       // 3 times
loop(a);            // never finishes

a.then(b);          // same as sequential
a.with(b);          // same as parallel
a.raceWith(b);      // same as race
a.until(test);      // interrupts a when true

// a group is a command, so groups can contain groups
```

## Misc

### Select at run time

```java
// all of these select one time, at the start

// two options
conditional(isHigh, armHigh, armLow);

// first true test wins. No true test: finishes immediately
LinkedHashMap<BooleanSupplier, Command> tests = new LinkedHashMap<>();
tests.put(sensor::isPressed, armHigh);
tests.put(() -> arm.getCurrentPosition() > 400, armLow);
branch(tests);

// by enum value
EnumMap<Level, Command> levels = new EnumMap<>(Level.class);
levels.put(Level.LOW, armLow);
levels.put(Level.HIGH, armHigh);
match(() -> level, levels);

// build at the start, from current values
// lazy has no requirements: add them
lazy(() -> {
  int target = arm.getCurrentPosition() + 200;
  return instant(() -> arm.setTargetPosition(target));
}).requiring(arm);
```

### Recipes

```java
// delay
sequential(waitMs(300), armUp);

// timeout after 1.5 s
armUp.raceWith(waitMs(1500));

// run until the sensor is pressed
runIntake.until(sensor::isPressed);

// cleanup for a full group: after a finish AND after a cancel
sequential(armUp, runIntake)
    .raceWith(onInterrupt(() -> intake.setPower(0)));

// during a path: the path end stops the intake
deadline(follow(follower, path), runIntake);

// start at 60 % of the path segment
parallel(
    follow(follower, path),
    sequential(waitUntil(() -> follower.completion() >= 0.6), armUp));

// AutoBuilder: auto.drive() also records the path for export
auto.then(parallel(auto.drive(path), armUp));
```

### Conflicts

```java
// conflict = a new command requires an object that is in use
//   new priority higher  -> running command is interrupted
//   priority equal       -> ConflictBehavior of the new command
//   new priority lower   -> BlockedBehavior of the new command
armUp.setPriority(1)                                // default 0
    .setConflictBehavior(ConflictBehavior.OVERRIDE) // default. CANCEL, QUEUE
    .setBlockedBehavior(BlockedBehavior.CANCEL)     // default. QUEUE
    // END is default. SUSPEND resumes later, without setStart
    .setInterruptedBehavior(InterruptedBehavior.END);

// a group requires all child objects, with the highest priority
// one conflict stops the full group
```

### Mistakes

```java
// BROKEN in 1.1.1: never finishes when the test is true
a.unless(test);
conditional(test, instant(() -> {}), a);  // use this

// BROKEN in 1.1.1: does not wait for the command
a.proxy();
instant(() -> Scheduler.schedule(a));     // use this to start and continue

// set...() on a group removes the group logic
sequential(a, b).setEnd(condition -> intake.setPower(0));  // wrong
// use the cleanup recipe

// stored data stays for the next run: reset it in setStart
int[] loops = {0};
Command count = Command.build()
    .setStart(() -> loops[0] = 0)
    .setExecute(() -> loops[0]++)
    .setDone(() -> loops[0] >= 5);

// two commands in ONE group can use the same object. No error, both run
```
