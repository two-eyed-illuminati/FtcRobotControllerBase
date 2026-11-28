package org.firstinspires.ftc.teamcode.TeleOp;

import com.qualcomm.robotcore.eventloop.opmode.OpModeManager;
import com.qualcomm.robotcore.eventloop.opmode.OpModeRegistrar;
import com.qualcomm.robotcore.util.RobotLog;

import org.firstinspires.ftc.robotcore.internal.opmode.OpModeMeta;
import org.firstinspires.ftc.teamcode.utils.Robot;
import org.firstinspires.ftc.teamcode.utils.mechanism.ContinuousMotorMechanism;
import org.firstinspires.ftc.teamcode.utils.mechanism.MotorMechanism;
import org.firstinspires.ftc.teamcode.utils.tuning.TuneKind;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

//Adds a "Tune <field>" OpMode for every motor mechanism declared as a public static field of Robot
public final class TuningRegistrar {
  private TuningRegistrar() {
  }

  @OpModeRegistrar
  public static void register(OpModeManager manager) {
    int count = 0;
    for (Field field : Robot.class.getFields()) {
      TuneKind kind = kindOf(field.getType());
      if (kind == null || !Modifier.isStatic(field.getModifiers())) continue;
      OpModeMeta meta = new OpModeMeta.Builder()
          .setName("Tune " + field.getName())
          .setGroup("Tuning")
          .setFlavor(OpModeMeta.Flavor.TELEOP)
          .build();
      manager.register(meta, new TuneMechanismOpMode(field.getName(), kind));
      RobotLog.i("[autotune] registered Tune %s (%s)", field.getName(), kind);
      count++;
    }
    RobotLog.i("[autotune] registered %d tuning OpModes", count);
  }

  private static TuneKind kindOf(Class<?> type) {
    if (ContinuousMotorMechanism.class.isAssignableFrom(type)) return TuneKind.VELOCITY;
    if (MotorMechanism.class.isAssignableFrom(type)) return TuneKind.POSITION;
    return null;
  }
}
