package org.firstinspires.ftc.teamcode.utils.log;

import com.pedropathing.follower.FollowerLog;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

final class PedroDebugLog {
  private Map<String, String> previous = new HashMap<>();
  private Map<String, String> current = new HashMap<>();
  private final Map<String, String> changed = new LinkedHashMap<>();

  // RunLog writes the returned map synchronously. A missing key must clear the viewer's last value.
  Map<String, String> changes(FollowerLog debug) {
    changed.clear();
    collect("pedro.drivetrain.", debug.drivetrain);
    collect("pedro.algorithm.", debug.algorithm);
    collect("pedro.localizer.", debug.localizer);
    collect("pedro.followState.", debug.followState);
    for (String key : previous.keySet()) {
      if (!current.containsKey(key)) changed.put(key, "<absent>");
    }
    previous.clear();
    Map<String, String> empty = previous;
    previous = current;
    current = empty;
    return changed;
  }

  private void collect(String prefix, Map<String, Object> fields) {
    if (fields == null) return;
    for (Map.Entry<String, Object> entry : fields.entrySet()) {
      String key = prefix + entry.getKey();
      Object value = entry.getValue();
      String text = String.valueOf(value);
      if (value != null && value.getClass().isArray()) {
        String wrapped = Arrays.deepToString(new Object[]{value});
        text = wrapped.substring(1, wrapped.length() - 1);
      }
      current.put(key, text);
      if (!text.equals(previous.get(key))) changed.put(key, text);
    }
  }
}
