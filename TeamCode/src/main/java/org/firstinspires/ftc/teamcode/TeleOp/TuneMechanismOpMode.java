package org.firstinspires.ftc.teamcode.TeleOp;

import com.qualcomm.robotcore.util.ElapsedTime;
import com.qualcomm.robotcore.util.RobotLog;

import org.firstinspires.ftc.teamcode.TeleOp.utils.TeleOpMode;
import org.firstinspires.ftc.teamcode.utils.Robot;
import org.firstinspires.ftc.teamcode.utils.mechanism.Mechanism;
import org.firstinspires.ftc.teamcode.utils.mechanism.VoltageDriven;
import org.firstinspires.ftc.teamcode.utils.tuning.TuneContext;
import org.firstinspires.ftc.teamcode.utils.tuning.TuneIO;
import org.firstinspires.ftc.teamcode.utils.tuning.TuneKind;
import org.firstinspires.ftc.teamcode.utils.tuning.TuneRunner;

import java.util.LinkedHashMap;
import java.util.Map;

//One instance per mechanism field in Robot; registered by TuningRegistrar as "Tune <field>"
public class TuneMechanismOpMode extends TeleOpMode {
  private final String fieldName;
  private final TuneKind kind;
  private TuneRunner runner;
  private boolean resultSaved;

  public TuneMechanismOpMode(String fieldName, TuneKind kind) {
    this.fieldName = fieldName;
    this.kind = kind;
  }

  @Override
  protected void onLoop() {
    if (runner == null) runner = createRunner();
    runner.step();
    Map<String, Object> report = new LinkedHashMap<>();
    runner.report(report);
    if (runner.holding() && !resultSaved) {
      TuneServer.save(fieldName, runner.result());
      resultSaved = true;
    }
    for (Map.Entry<String, Object> line : report.entrySet()) Robot.telemetry.addData(line.getKey(), line.getValue());
    if (resultSaved) Robot.telemetry.addData("result", "go to http://192.168.43.1:8080" + TuneServer.PATH + " for the line to paste");
  }

  //The SDK reuses this instance, so the next run must start from Preflight
  @Override
  protected void onStop() {
    if (runner != null) runner.stop("OpMode stopped");
    runner = null;
    resultSaved = false;
  }

  private TuneRunner createRunner() {
    Mechanism mechanism;
    try {
      mechanism = (Mechanism) Robot.class.getField(fieldName).get(null);
    } catch (ReflectiveOperationException e) {
      throw new IllegalStateException("Robot." + fieldName + " is not readable", e);
    }
    if (mechanism == null) throw new IllegalStateException("Robot." + fieldName + " is null; create it in Robot.onInit");
    VoltageDriven motor = (VoltageDriven) mechanism;
    ElapsedTime clock = new ElapsedTime();
    TuneIO io = new TuneIO() {
      @Override
      public double seconds() {
        return clock.seconds();
      }

      @Override
      public double position() {
        return kind == TuneKind.POSITION ? mechanism.getPos() : 0;
      }

      @Override
      public double velocity() {
        return mechanism.getVel();
      }

      @Override
      public double batteryVolts() {
        return Robot.batteryVolts();
      }

      @Override
      public void setVolts(double volts) {
        motor.setVolts(volts);
      }
    };
    TuneContext ctx = new TuneContext(io, kind, fieldName, mechanism.maxVolts, mechanism.topFraction,
        mechanism.minPos, mechanism.maxPos, motor.unitsPerTick(), RobotLog::i);
    return new TuneRunner(ctx);
  }
}
