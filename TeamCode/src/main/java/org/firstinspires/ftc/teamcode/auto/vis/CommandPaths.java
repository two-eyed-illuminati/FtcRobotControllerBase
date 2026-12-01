package org.firstinspires.ftc.teamcode.auto.vis;

import com.pedropathing.ivy.Command;
import com.pedropathing.paths.Path;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds the paths inside a Command. Ivy groups keep their children in private fields,
 * so this reads those fields by reflection; it is written for Ivy 1.1.1.
 */
final class CommandPaths {
  private static final Map<String, String> UNRELIABLE = new HashMap<>();

  static {
    UNRELIABLE.put("Conditional", "its branches are not readable, so paths inside it are missed");
    UNRELIABLE.put("Lazy", "its command is not readable, so paths inside it are missed");
    UNRELIABLE.put("Loop", "its command is not readable, so paths inside it are missed");
    UNRELIABLE.put("Branch", "only one branch runs, but the paths of every branch are counted");
    UNRELIABLE.put("Match", "only one case runs, but the paths of every case are counted");
    UNRELIABLE.put("Repeat", "it runs its command several times, but the paths are counted once");
  }

  private final Map<Command, Path> drives = new IdentityHashMap<>();
  private final Set<String> warned = new HashSet<>();

  void register(Command command, Path path) {
    drives.put(command, path);
  }

  List<Path> pathsIn(Command command) {
    List<Path> paths = new ArrayList<>();
    collect(command, paths, Collections.newSetFromMap(new IdentityHashMap<>()));
    return paths;
  }

  private void collect(Object node, List<Path> paths, Set<Object> visited) {
    if (node == null || !visited.add(node)) return;
    if (node instanceof Collection) {
      for (Object item : (Collection<?>) node) collect(item, paths, visited);
    } else if (node instanceof Map) {
      for (Map.Entry<?, ?> entry : ((Map<?, ?>) node).entrySet()) {
        collect(entry.getKey(), paths, visited);
        collect(entry.getValue(), paths, visited);
      }
    } else if (node instanceof Object[]) {
      for (Object item : (Object[]) node) collect(item, paths, visited);
    } else if (node instanceof Command) {
      collectFromCommand((Command) node, paths, visited);
    }
  }

  private void collectFromCommand(Command command, List<Path> paths, Set<Object> visited) {
    Path path = drives.get(command);
    if (path != null) {
      paths.add(path);
      return;
    }
    warnIfUnreliable(command);
    for (Class<?> type = command.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
      for (Field field : type.getDeclaredFields()) {
        if (Modifier.isStatic(field.getModifiers())) continue;
        try {
          field.setAccessible(true);
          collect(field.get(command), paths, visited);
        } catch (ReflectiveOperationException | RuntimeException e) {
          warn(type.getName() + "." + field.getName(), "could not be read (" + e + "), so paths inside it are missed");
        }
      }
    }
  }

  private void warnIfUnreliable(Command command) {
    String reason = UNRELIABLE.get(command.getClass().getSimpleName());
    if (reason != null) warn(command.getClass().getSimpleName(), reason);
  }

  private void warn(String subject, String reason) {
    if (warned.add(subject)) System.out.println("CommandPaths: " + subject + ": " + reason);
  }
}
