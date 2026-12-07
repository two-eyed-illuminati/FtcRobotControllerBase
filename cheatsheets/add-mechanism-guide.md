# Add a mechanism, motor or servo

```text
1 plug in ─► 2 Driver Hub config ─► 3 field in Robot.java ─► 4 create in onInit
   ─► 5 measure limits ("Test <field>") ─► 6 tune ("Tune <field>", motors only) ─► 7 use in commands
```

## 0. Select the type

| Hardware | Class | Position units | Tune OpMode |
|---|---|---|---|
| Arm, lift, turret (motor + encoder) | `MotorMechanism` | any (deg, in) | POSITION |
| Flywheel, intake (motor, speed) | `ContinuousMotorMechanism` | units/s | VELOCITY |
| Standard servo (claw, wrist) | `ServoMechanism` | **degrees** | none |
| 2 motors on 1 mechanism | `MotorMechanism(new DualMotor(m1, m2), ...)` | any | POSITION |
| Raw part (LED, CR servo, sensor) | none: `public static` hardware field | N/A | none |

Only `public static` fields of a `Mechanism` type in `Robot` get the "Test" and "Tune" OpModes.

## 1. Plug in

- Motor: power cable to a **motor port (0–3)**. For position or velocity control, also connect the **encoder cable to the same port number**.
- Servo: **servo port (0–5)**. The black wire goes to the side with the "−".
- Write down: hub (Control Hub or Expansion Hub), port, name.

## 2. Driver Hub configuration

1. Driver Hub: **⋮ → Configure Robot**.
2. Select the active configuration → **Edit**. (Or **New**. Then **Scan**.)
3. **Control Hub Portal** → select the hub: **Control Hub** or **Expansion Hub 2**.
4. **Motors** or **Servos** → find the port.
5. Select the device type:
   - Motor: the real model, e.g. `GoBILDA 5202/3/4 series`, `REV Robotics Ultraplanetary HD Hex Motor`. The type sets ticks per revolution and the SDK default PID.
   - Servo: `Servo` for position. `Continuous Rotation Servo` for a CR servo.
6. Type the name, e.g. `arm`. **Case-sensitive. It must be the same as the string in code.**
7. **Done → Done → Save**. Keep the same configuration name to overwrite it.
8. Make sure that this configuration is **active** (name at the top right of the main screen).

## 3. Field in Robot.java

```java
// utils/Robot.java, in "//Mechanisms"
public static MotorMechanism arm;
public static ContinuousMotorMechanism flywheel;
public static ServoMechanism claw;

// setpoints or other relevant constants
public static double ARM_SCORE_DEG = 120;
```

## 4. Create it in onInit

Imports: `DcMotor`, `DcMotorEx`, `DcMotorSimple`, `Servo` (`com.qualcomm.robotcore.hardware`), the mechanism classes (`utils.mechanism`), `Controller` (`utils`).

```java
@Override
protected void onInit(HardwareMap hardwareMap){
  if (!initialized){
    DcMotorEx armMotor = hardwareMap.get(DcMotorEx.class, "arm");   // name from step 2
    armMotor.setDirection(DcMotorSimple.Direction.REVERSE);         // BEFORE the constructor
    //                     motor     minPos maxPos minEnc maxEnc maxVel
    arm = new MotorMechanism(armMotor, 0,     180,   0,     1200,  180);

    DcMotorEx flyMotor = hardwareMap.get(DcMotorEx.class, "flywheel");
    //                                  motor     units/tick  maxVel
    flywheel = new ContinuousMotorMechanism(flyMotor, 360.0 / 28, 36000);

    Servo clawServo = hardwareMap.get(Servo.class, "claw");
    //                         servo      minDeg maxDeg minServo maxServo rev/s
    claw = new ServoMechanism(clawServo, 0,     90,    0.20,    0.75,    0.8);
  }
  // the SDK resets these each OpMode: set them each time
  arm.motor.setDirection(DcMotorSimple.Direction.REVERSE);
  arm.motor.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
  flywheel.motor.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.FLOAT);
}
```

<details>
<summary>Why set the direction before the constructor</summary>

`MotorMechanism` reads `getCurrentPosition()` in its constructor and holds that position with `RUN_TO_POSITION`.
The direction changes the sign of the encoder. If you set the direction after, the hold target has the wrong sign and the motor drives away.
</details>

### Calculate the constructor values

| Value | Formula | Example |
|---|---|---|
| `maxEncoderPos` (motor) | (`maxPos` − `minPos`) / 360 × `T` | 180° arm, `T` = 2400 → 1200 |
| `posPerEncoderTick` (continuous) | 360 / `T` | bare goBILDA, `T` = 28 → 12.86 |
| `maxVel` (motor, continuous) | `RPM` × 6 (deg/s) | 6000 RPM → 36000 |
| `maxVel` (servo) | 60 / `s60` / 360 (rev/s) | 0.2 s/60° → 0.83 |

- `T`: encoder ticks per revolution of the **output** = motor ticks/rev × external gear ratio. Example: goBILDA 312 RPM = 537.7 ticks/rev; with a 4.46:1 chain → 2400.
- `RPM`: free speed of the output shaft. 1 RPM = 6 deg/s.
- `s60`: servo datasheet speed, seconds per 60°.
- Units are free for a motor (degrees, inches). `maxVel` must use the same units per second.

## 5. Measure limits: "Test \<field\>"

The OpMode appears automatically in group **Testing**.

| Input (gamepad 1) | Action |
|---|---|
| Right stick Y | Moves the target position (velocity for continuous) |
| D-pad ↑ / ↓ | Speed multiplier × 2 / ÷ 2. Start: 1/64 |

Telemetry: `pos`, `target`, `vel`, `multiplier`, `battery`.

### Motor: find the encoder range

1. Put the mechanism at its **minimum** (for example, arm down). Then power on the robot. The encoder is 0 at power-on.
2. Temporarily set units = ticks: `new MotorMechanism(armMotor, 0, 5000, 0, 5000, 2000)`.
3. Run "Test arm". Move slowly to the maximum. `pos` = ticks. Write it down.
4. Check: positive stick → `pos` increases. If not, change the direction.
5. Put the real values back: `minPos`, `maxPos`, `minEncoderPos = 0`, `maxEncoderPos` = the measured ticks.

### Servo: find the servo range

1. Temporarily set units = servo position: `new ServoMechanism(clawServo, 0, 1, 0, 1, 1.0 / 360)`. (`maxVel` 1/360 rev/s = 1 unit/s.)
2. Run "Test claw". Move slowly. **Stop before a hard stop**: a servo against a stop gets hot and can break.
3. Write down `pos` at each end. Use them as `minServoPos` and `maxServoPos`.
4. Put the real values back, in **degrees**.

### Continuous: check the speed

- Run "Test flywheel". Full stick at multiplier 1 → `vel` must come near `maxVel`.
- `vel` is negative with positive stick: change the direction.

## 6. Tune (motor or continuous motor mechanisms only)

To tune:

1. Charge the battery: **≥ 11.5 V**.
2. Position mechanism: put it **near the middle** of its travel. It needs room to both limits.
3. Run **Tuning → "Tune \<field\>"**. Do not touch the mechanism. Stages:
   - Position: `Preflight → Breakaway → RelayTune → Hold`
   - Velocity: `Preflight → Breakaway → Identify → RelayTune → Hold`
4. At **Hold**, push the mechanism a little. It must return smoothly.
5. Open **http://192.168.43.1:8080/mech-tune** (laptop on the robot Wi-Fi). Copy the `line` of your field.
6. Paste it as the last constructor argument:

```java
arm = new MotorMechanism(armMotor, 0, 180, 0, 1200, 180,
    new Controller(0.4120, 0.0000, 0.1830, 0.004210));
```

<details>
<summary>Tuner aborts</summary>

| Message | Fix |
|---|---|
| `battery ... < 11.50 V` | Charge |
| `mechanism moves at 0 V` | Wait until it stops. Gravity: support it |
| `needs ... room to both limits` | Move it to the middle |
| `within ... of limits` | Travel too small, or limits wrong (step 5) |
| `stalled: ... V with no motion` | Jammed, or encoder not connected |
| `loop stalled` | Slow loop: remove other loop code |

Settings: `TuneConfig` in FTC Dashboard.
</details>

## 7. Use it

```java
// mechanism, target, maxVel, mode, margin
Command armUp = new MechanismCommand(arm, Robot.ARM_SCORE_DEG, 180, MechanismCommand.Mode.GO_TO, 2);

auto.then(armUp, 0.8);                                   // auto: viewer waits 0.8 s
auto.then(parallel(auto.drive(path), armUp));             // auto: during a path
if (gamepad1.aWasPressed()) Scheduler.schedule(armUp);    // TeleOp: onLoop()

// flywheel: target = velocity. Finishes within 600 deg/s of the target
// no controller: keeps the speed after the end. Controller: power 0 at the end
Command spinUp = new MechanismCommand(flywheel, 30000, 36000, MechanismCommand.Mode.GO_TO, 600);

// GO_GREATER / GO_LESS drive to maxPos / minPos, NOT to the target
// they finish when they pass the target
```

See the [Ivy cheatsheet](ivy-cheatsheet.md) for groups and recipes.

## Mistakes

| Symptom | Cause | Fix |
|---|---|---|
| `NullPointerException` / "is null; create it in Robot.onInit" | Field declared, not created | Step 4 |
| "Unable to find a hardware device with name" | Name in code ≠ name in config, or wrong config active | Step 2 |
| No "Test"/"Tune" OpMode | Field is not `public static`, or type is not a `Mechanism` | Step 3 |
| Motor runs to one end only | `minEncoderPos > maxEncoderPos`: the clamp fails | Change direction; keep min < max |
| Motor drives away at init | Direction set after the constructor | Step 4 |
| Positions shift between runs | Mechanism was not at the minimum at power-on | Step 5.1 |
| Custom controller does nothing | `setPos` is not called each loop | Use `MechanismCommand`, or call `setPos` in `onLoop` |
| Arm falls after a command | Custom controller: power 0 at the end | Expected. Use no controller to hold |
| Servo position wrong in auto | `ServoMechanism` units are not degrees, or `maxVel` wrong | Step 4 table |
| Command never finishes | `margin` too small, or target outside `[minPos, maxPos]` | Bigger margin; target in range |
| Viewer: command = 0.5 s | `MechanismCommand` has no readable duration | `auto.then(cmd, seconds)` |
