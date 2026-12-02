package org.firstinspires.ftc.teamcode.TeleOp;

import com.qualcomm.robotcore.util.ElapsedTime;
import com.qualcomm.robotcore.util.RobotLog;

import org.firstinspires.ftc.teamcode.TeleOp.utils.TeleOpMode;
import org.firstinspires.ftc.teamcode.utils.Clamp;
import org.firstinspires.ftc.teamcode.utils.Robot;
import org.firstinspires.ftc.teamcode.utils.mechanism.ContinuousMotorMechanism;
import org.firstinspires.ftc.teamcode.utils.mechanism.Mechanism;

//One instance per mechanism field in Robot; registered by TestRegistrar as "Test <field>"
//Right stick Y moves the position (velocity for a continuous mechanism); dpad up/down doubles or halves the speed multiplier
public class TestMechanismOpMode extends TeleOpMode {
  private static final double START_MULTIPLIER = 1.0 / 64;
  private static final double MAX_MULTIPLIER = 1;
  private static final double STICK_DEADZONE = 0.05;

  private final String fieldName;
  private final ElapsedTime clock = new ElapsedTime();
  private Mechanism mechanism;
  private boolean continuous;
  private double multiplier;
  private double target;
  private double lastSeconds;

  public TestMechanismOpMode(String fieldName) {
    this.fieldName = fieldName;
  }

  @Override
  protected void onLoop() {
    if (mechanism == null) begin();
    double now = clock.seconds();
    double dt = now - lastSeconds;
    lastSeconds = now;

    changeMultiplier();
    double stick = -gamepad1.right_stick_y;
    double rate = Math.abs(stick) < STICK_DEADZONE ? 0 : stick * mechanism.maxVel * multiplier;
    target = continuous ? rate : Clamp.clamp(target + rate * dt, mechanism.minPos, mechanism.maxPos);
    mechanism.setPos(target);

    Robot.telemetry.addData("mechanism", fieldName);
    Robot.telemetry.addData("pos", mechanism.getPos());
    Robot.telemetry.addData(continuous ? "target vel" : "target pos", target);
    Robot.telemetry.addData("vel", mechanism.getVel());
    Robot.telemetry.addData("multiplier", multiplier);
    Robot.telemetry.addData("battery", Robot.batteryVolts());
  }

  //The SDK reuses this instance, so the next run must start again
  @Override
  protected void onStop() {
    if (mechanism != null) mechanism.stopSoftwareControl();
    RobotLog.i("[mechtest] stopped %s at pos=%.3f target=%.3f multiplier=%.5f", fieldName, mechanism == null ? Double.NaN : mechanism.getPos(), target, multiplier);
    mechanism = null;
  }

  private void begin() {
    try {
      mechanism = (Mechanism) Robot.class.getField(fieldName).get(null);
    } catch (ReflectiveOperationException e) {
      throw new IllegalStateException("Robot." + fieldName + " is not readable", e);
    }
    if (mechanism == null) throw new IllegalStateException("Robot." + fieldName + " is null; create it in Robot.onInit");
    continuous = mechanism instanceof ContinuousMotorMechanism;
    multiplier = START_MULTIPLIER;
    target = continuous ? 0 : mechanism.getPos();
    clock.reset();
    lastSeconds = 0;
    RobotLog.i("[mechtest] start: field=%s type=%s limits=[%.2f, %.2f] maxVel=%.2f multiplier=%.5f (max %.2f) deadzone=%.2f",
        fieldName, mechanism.getClass().getSimpleName(), mechanism.minPos, mechanism.maxPos, mechanism.maxVel, multiplier, MAX_MULTIPLIER, STICK_DEADZONE);
  }

  private void changeMultiplier() {
    boolean up = gamepad1.dpadUpWasPressed();
    boolean down = gamepad1.dpadDownWasPressed();
    if (!up && !down) return;
    if (up) multiplier = Math.min(MAX_MULTIPLIER, multiplier * 2);
    if (down) multiplier /= 2;
    RobotLog.i("[mechtest] %s multiplier=%.5f", fieldName, multiplier);
  }
}
