package org.firstinspires.ftc.teamcode.utils.log;

import com.pedropathing.ivy.Command;
import com.pedropathing.ivy.Scheduler;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Read-only snapshots of Ivy 1.1.1. Never poll done() or invoke a group's suppliers. */
final class IvyLog {
  private static final int MAX_DEPTH = 32;
  private final Consumer<String> warn;
  private final Map<Object, String> resources = new IdentityHashMap<>();
  private final Map<Command, Integer> ids = new IdentityHashMap<>();
  private final Map<Class<?>, Children> adapters = new HashMap<>();
  private final Map<String, String> changes = new LinkedHashMap<>();
  private Map<String, String> previous = new LinkedHashMap<>();
  private Map<String, String> current = new LinkedHashMap<>();
  private final Field running;
  private final Field queued;
  private final Field suspended;
  private final Field requirements;
  private int loop;
  private boolean depthWarning;

  IvyLog(Map<Object, String> names, Consumer<String> warn) throws ReflectiveOperationException {
    this.warn = warn;
    resources.putAll(names);
    running = field(Scheduler.class, "runningCommands");
    queued = field(Scheduler.class, "queuedCommands");
    suspended = field(Scheduler.class, "suspendedCommands");
    requirements = field(Scheduler.class, "activeRequirements");
  }

  private static Field field(Class<?> type, String name) throws NoSuchFieldException {
    Field field = type.getDeclaredField(name);
    field.setAccessible(true);
    return field;
  }

  private String resource(Object key) {
    String name = resources.get(key);
    if (name == null) {
      name = key.getClass().getSimpleName() + "#" + (resources.size() + 1);
      resources.put(key, name);
    }
    return name;
  }

  private int id(Command command) {
    Integer known = ids.get(command);
    if (known != null) return known;
    int id = ids.size() + 1;
    ids.put(command, id);
    String type = command.getClass().getSimpleName();
    if (type.isEmpty()) type = command.getClass().getName();
    List<String> names = new ArrayList<>();
    for (Object key : command.requirements()) names.add(resource(key));
    changes.put("ivy.definition." + id, type + " priority=" + command.priority() + " requires=" + names);
    return id;
  }

  // RunLog serializes the returned map before the next capture.
  Map<String, String> capture(boolean before) throws IllegalAccessException {
    if (before) loop++;
    changes.clear();
    roots(running, "running");
    roots(queued, "queued");
    roots(suspended, "suspended");
    for (Map.Entry<?, ?> entry : ((Map<?, ?>) requirements.get(null)).entrySet()) {
      current.put("ivy.owner." + resource(entry.getKey()), String.valueOf(id((Command) entry.getValue())));
    }
    return diff(before ? "before" : "after");
  }

  Map<String, String> stop() {
    changes.clear();
    return diff("stop");
  }

  private Map<String, String> diff(String phase) {
    for (Map.Entry<String, String> entry : current.entrySet()) {
      if (!entry.getValue().equals(previous.get(entry.getKey()))) changes.put(entry.getKey(), entry.getValue());
    }
    for (String key : previous.keySet()) {
      if (!current.containsKey(key)) changes.put(key, phase.equals("stop") ? "run stopped" : "absent");
    }
    previous.clear();
    Map<String, String> empty = previous;
    previous = current;
    current = empty;
    if (!changes.isEmpty()) {
      changes.put("ivy.loop", Integer.toString(loop));
      changes.put("ivy.phase", phase);
    }
    return changes;
  }

  private void roots(Field field, String state) throws IllegalAccessException {
    for (Object command : (Iterable<?>) field.get(null)) visit((Command) command, state, 0);
  }

  private void visit(Command command, String state, int depth) {
    if (command == null) return;
    int id = id(command);
    String key = "ivy.state." + id;
    if (current.containsKey(key)) return;
    current.put(key, state);
    if (state.equals("queued") || state.equals("suspended")) return;
    if (depth >= MAX_DEPTH) {
      if (!depthWarning) warn.accept("Ivy depth limit reached at " + id);
      depthWarning = true;
      return;
    }
    Class<?> type = command.getClass();
    try {
      Children children = adapters.get(type);
      if (children == null) {
        children = adapter(type);
        adapters.put(type, children);
      }
      children.read(command, "running parent=" + id, depth + 1);
    } catch (ReflectiveOperationException | RuntimeException e) {
      adapters.put(type, LEAF);
      warn.accept("Cannot inspect Ivy children of " + type.getName() + ": " + e);
    }
  }

  private interface Children {
    void read(Command parent, String state, int depth) throws IllegalAccessException;
  }

  private static final Children LEAF = (parent, state, depth) -> {};

  private Children adapter(Class<?> type) throws NoSuchFieldException {
    switch (type.getName()) {
      case "com.pedropathing.ivy.groups.Sequential":
      case "com.pedropathing.ivy.groups.Repeat": {
        Field list = field(type, "commands");
        Field index = field(type, "index");
        return (parent, state, depth) -> {
          List<?> children = (List<?>) list.get(parent);
          int i = index.getInt(parent);
          if (children != null && i >= 0 && i < children.size()) {
            visit((Command) children.get(i), state + " slot=" + i, depth);
          }
        };
      }
      case "com.pedropathing.ivy.groups.Parallel":
      case "com.pedropathing.ivy.groups.Race":
      case "com.pedropathing.ivy.groups.Deadline": {
        // Deadline stores only companions here. Its main command is captured by a lambda.
        Field map = field(type, "commands");
        return (parent, state, depth) -> {
          for (Map.Entry<?, ?> child : ((Map<?, ?>) map.get(parent)).entrySet()) {
            if (Boolean.FALSE.equals(child.getValue())) visit((Command) child.getKey(), state, depth);
          }
        };
      }
      case "com.pedropathing.ivy.commands.Branch":
      case "com.pedropathing.ivy.commands.Conditional":
      case "com.pedropathing.ivy.commands.Match":
      case "com.pedropathing.ivy.commands.Lazy": {
        Field selected = field(type, type.getSimpleName().equals("Lazy") ? "command" : "selected");
        return (parent, state, depth) -> visit((Command) selected.get(parent), state, depth);
      }
      default:
        return LEAF;
    }
  }
}
