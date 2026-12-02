package org.firstinspires.ftc.teamcode.auto.vis;

import com.pedropathing.ivy.Command;
import com.pedropathing.ivy.commands.Commands;

import java.lang.reflect.Field;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Reads how long a command waits, without running it. waitMs keeps its duration in a lambda,
 * and Ivy groups keep their children in private fields, so this reads both by reflection;
 * it is written for Ivy 1.1.1. Anything it cannot read counts as {@link AutoPlan#ASSUMED_COMMAND_SECONDS}.
 */
final class CommandDurations {
  private final Set<String> warned = new HashSet<>();

  double secondsOf(Command command) {
    switch (command.getClass().getSimpleName()) {
      case "Sequential": return sum(children(command));
      case "Parallel": return max(children(command));
      case "Race": return min(children(command));
    }
    Double waited = waitMsSeconds(command);
    if (waited != null) return waited;
    warn(command.getClass().getSimpleName(), "has no readable duration, assumed " + AutoPlan.ASSUMED_COMMAND_SECONDS + " s");
    return AutoPlan.ASSUMED_COMMAND_SECONDS;
  }

  private double sum(List<Command> children) {
    double total = 0;
    for (Command child : children) total += secondsOf(child);
    return total;
  }

  private double max(List<Command> children) {
    double longest = 0;
    for (Command child : children) longest = Math.max(longest, secondsOf(child));
    return longest;
  }

  private double min(List<Command> children) {
    double shortest = Double.MAX_VALUE;
    for (Command child : children) shortest = Math.min(shortest, secondsOf(child));
    return children.isEmpty() ? 0 : shortest;
  }

  private List<Command> children(Command group) {
    Object held = read(group, "commands");
    if (held instanceof Map) held = ((Map<?, ?>) held).keySet();
    List<Command> children = new java.util.ArrayList<>();
    if (held instanceof Collection) {
      for (Object item : (Collection<?>) held) children.add((Command) item);
    } else {
      warn(group.getClass().getSimpleName(), "children are not readable, so its duration is missed");
    }
    return children;
  }

  /** waitMs(ms) is a command whose done check is a lambda from Commands that captured an AtomicLong and the milliseconds. */
  private Double waitMsSeconds(Command command) {
    Object done = read(command, "done");
    if (done == null || !done.getClass().getName().startsWith(Commands.class.getName() + "$$Lambda")) return null;
    Double milliseconds = null;
    boolean capturesStartTime = false;
    for (Field field : done.getClass().getDeclaredFields()) {
      Object captured = get(field, done);
      if (captured instanceof AtomicLong) capturesStartTime = true;
      if (captured instanceof Double) milliseconds = (Double) captured;
    }
    return capturesStartTime && milliseconds != null ? milliseconds / 1000.0 : null;
  }

  private Object read(Object owner, String name) {
    for (Class<?> type = owner.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
      try {
        return get(type.getDeclaredField(name), owner);
      } catch (NoSuchFieldException e) {
        continue;
      }
    }
    return null;
  }

  private Object get(Field field, Object owner) {
    try {
      field.setAccessible(true);
      return field.get(owner);
    } catch (ReflectiveOperationException | RuntimeException e) {
      warn(field.getDeclaringClass().getName() + "." + field.getName(), "could not be read (" + e + ")");
      return null;
    }
  }

  private void warn(String subject, String reason) {
    if (warned.add(subject)) System.out.println("CommandDurations: " + subject + ": " + reason);
  }
}
