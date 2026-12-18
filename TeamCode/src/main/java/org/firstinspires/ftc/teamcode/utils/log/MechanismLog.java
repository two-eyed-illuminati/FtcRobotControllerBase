package org.firstinspires.ftc.teamcode.utils.log;

import com.qualcomm.robotcore.hardware.DcMotorEx;

import org.firstinspires.ftc.teamcode.TeleOp.utils.MechanismFields;
import org.firstinspires.ftc.teamcode.utils.helpers.Controller;
import org.firstinspires.ftc.teamcode.utils.mechanism.ContinuousMotorMechanism;
import org.firstinspires.ftc.teamcode.utils.mechanism.Mechanism;
import org.firstinspires.ftc.teamcode.utils.mechanism.MotorMechanism;
import org.firstinspires.ftc.teamcode.utils.mechanism.ServoMechanism;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

final class MechanismLog {
  final Map<Object, String> names = new IdentityHashMap<>();
  final Map<String, String> configuration = new LinkedHashMap<>();
  private final List<Channel> channels = new ArrayList<>();
  private final Map<String, String> values = new LinkedHashMap<>();
  private final Consumer<String> warn;
  int failures;

  MechanismLog(Class<?> robot, Consumer<String> warn) {
    this.warn = warn;
    for (Field field : MechanismFields.of(robot)) {
      try {
        Mechanism mechanism = (Mechanism) field.get(null);
        if (mechanism == null) {
          warn.accept("Skipping uninitialized mechanism " + field.getName());
          continue;
        }
        channels.add(new Channel("mechanism." + field.getName() + ".", mechanism));
        names.put(mechanism, "mechanism." + field.getName());
      } catch (IllegalAccessException | RuntimeException e) {
        warn.accept("Cannot bind " + field.getName() + ": " + e);
      }
    }
  }

  // RunLog consumes this map synchronously before the next loop.
  Map<String, String> sample() {
    values.clear();
    for (Channel channel : channels) {
      try {
        channel.read();
        if (channel.failed) {
          values.put(channel.prefix + "status", "ok");
          channel.failed = false;
        }
      } catch (RuntimeException e) {
        failures++;
        if (!channel.failed) warn.accept(channel.prefix + "read failed: " + e);
        channel.failed = true;
        values.put(channel.prefix + "status", "read failed");
      }
    }
    return values;
  }

  private final class Channel {
    final String prefix;
    final Mechanism mechanism;
    boolean failed;

    Channel(String prefix, Mechanism mechanism) {
      this.prefix = prefix;
      this.mechanism = mechanism;
      configuration.put(prefix + "type", mechanism.getClass().getSimpleName());
      configuration.put(prefix + "minPos", String.valueOf(mechanism.minPos));
      configuration.put(prefix + "maxPos", String.valueOf(mechanism.maxPos));
      configuration.put(prefix + "maxVel", String.valueOf(mechanism.maxVel));
      configuration.put(prefix + "customControl", String.valueOf(mechanism.usingCustomController));
      Controller controller = mechanism.controller;
      if (controller != null) {
        configuration.put(prefix + "kS", String.valueOf(controller.kS));
        configuration.put(prefix + "kV", String.valueOf(controller.kV));
        configuration.put(prefix + "kP", String.valueOf(controller.kP));
        configuration.put(prefix + "kD", String.valueOf(controller.kD));
        configuration.put(prefix + "kA", String.valueOf(controller.kA));
      }
    }

    void read() {
      if (mechanism instanceof ContinuousMotorMechanism) {
        double velocity = mechanism.getVel();
        put("targetVel", mechanism.targetVel);
        put("vel", velocity);
        put("velError", mechanism.targetVel - velocity);
        motor(((ContinuousMotorMechanism) mechanism).motor);
        return;
      }

      double position = mechanism.getPos();
      put("targetPos", mechanism.targetPos);
      put("posError", mechanism.targetPos - position);
      if (mechanism instanceof ServoMechanism) {
        // The SDK reports the command. ServoMechanism estimates motion without a sensor.
        put("estimatedPos", position);
        put("servoCommand", ((ServoMechanism) mechanism).servo.getPosition());
        return;
      }
      put("pos", position);
      put("vel", mechanism.getVel());
      if (mechanism instanceof MotorMechanism) {
        put("velocityLimit", mechanism.targetVel);
        motor(((MotorMechanism) mechanism).motor);
      } else {
        put("targetVel", mechanism.targetVel);
      }
    }

    void motor(DcMotorEx motor) {
      put("power", motor.getPower());
      values.put(prefix + "mode", motor.getMode().name());
    }

    void put(String key, double value) {
      if (!Double.isFinite(value)) throw new IllegalStateException(key + " is " + value);
      values.put(prefix + key, Double.toString(value));
    }
  }
}
