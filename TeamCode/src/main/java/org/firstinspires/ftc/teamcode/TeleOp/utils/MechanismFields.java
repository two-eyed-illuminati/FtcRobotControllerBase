package org.firstinspires.ftc.teamcode.TeleOp.utils;

import org.firstinspires.ftc.teamcode.utils.mechanism.Mechanism;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

//The public static mechanism fields of a robot class; the tuning and test OpModes are made for each
public final class MechanismFields {
  private MechanismFields() {
  }

  public static List<Field> of(Class<?> robot) {
    List<Field> fields = new ArrayList<>();
    for (Field field : robot.getFields()) {
      if (Modifier.isStatic(field.getModifiers()) && Mechanism.class.isAssignableFrom(field.getType())) {
        fields.add(field);
      }
    }
    return fields;
  }
}
