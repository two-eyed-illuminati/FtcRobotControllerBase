package org.firstinspires.ftc.teamcode.TeleOp.utils;

import android.content.Context;

import com.qualcomm.robotcore.util.ReadWriteFile;
import com.qualcomm.robotcore.util.RobotLog;
import com.qualcomm.robotcore.util.WebHandlerManager;

import org.firstinspires.ftc.ftccommon.external.WebHandlerRegistrar;
import org.firstinspires.ftc.teamcode.utils.tuning.TuneResult;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;

import fi.iki.elonen.NanoHTTPD;

//Serves the latest tuning result of every mechanism at http://<robot controller>:8080/mech-tune
//and keeps it in a file, so it survives a restart of the robot controller
public final class TuneServer {
  public static final String PATH = "/mech-tune";
  private static final File FILE = new File("/sdcard/FIRST/mech-tune.json");

  private static JSONObject results = new JSONObject();

  private TuneServer() {
  }

  @WebHandlerRegistrar
  public static void register(Context context, WebHandlerManager manager) {
    load();
    manager.register(PATH, session -> {
      RobotLog.i("[autotune] served %s", PATH);
      return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK, "application/json", json());
    });
    RobotLog.i("[autotune] serving tuning results at %s, stored in %s (%d loaded)", PATH, FILE, results.length());
  }

  public static synchronized void save(String field, TuneResult result) {
    load();
    try {
      results.put(field, new JSONObject()
          .put("line", result.snippet())
          .put("summary", result.summary())
          .put("savedAtMs", System.currentTimeMillis()));
    } catch (JSONException e) {
      throw new IllegalStateException("Could not record the tuning result of " + field, e);
    }
    ReadWriteFile.writeFile(FILE, results.toString());
    RobotLog.i("[autotune] saved %s to %s: %s", field, FILE, result.snippet());
  }

  private static synchronized String json() {
    load();
    return results.toString();
  }

  private static synchronized void load() {
    if (!FILE.exists()) return;
    try {
      results = new JSONObject(ReadWriteFile.readFile(FILE));
    } catch (JSONException e) {
      RobotLog.e("[autotune] ignoring unreadable %s: %s", FILE, e);
    }
  }
}
