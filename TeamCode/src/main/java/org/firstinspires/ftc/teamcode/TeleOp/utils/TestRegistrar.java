package org.firstinspires.ftc.teamcode.TeleOp.utils;

import com.qualcomm.robotcore.eventloop.opmode.OpModeManager;
import com.qualcomm.robotcore.eventloop.opmode.OpModeRegistrar;
import com.qualcomm.robotcore.util.RobotLog;

import org.firstinspires.ftc.robotcore.internal.opmode.OpModeMeta;
import org.firstinspires.ftc.teamcode.utils.Robot;

import java.lang.reflect.Field;

//Adds a "Test <field>" OpMode for every mechanism declared as a public static field of Robot
public final class TestRegistrar {
  private TestRegistrar() {
  }

  @OpModeRegistrar
  public static void register(OpModeManager manager) {
    int count = 0;
    for (Field field : MechanismFields.of(Robot.class)) {
      OpModeMeta meta = new OpModeMeta.Builder()
          .setName("Test " + field.getName())
          .setGroup("Testing")
          .setFlavor(OpModeMeta.Flavor.TELEOP)
          .build();
      manager.register(meta, new TestMechanismOpMode(field.getName()));
      RobotLog.i("[mechtest] registered Test %s", field.getName());
      count++;
    }
    RobotLog.i("[mechtest] registered %d test OpModes", count);
  }
}
