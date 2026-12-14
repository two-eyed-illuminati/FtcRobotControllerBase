package org.firstinspires.ftc.teamcode.utils;

import com.skeletonarmy.marrow.weaver.PathConfig;
import com.skeletonarmy.marrow.weaver.Weaver;
import com.skeletonarmy.marrow.zones.Zone;

import java.util.Collections;
import java.util.List;

/** Shared dimensions in inches. Fixed obstacles use absolute field coordinates for both alliances. */
public final class WeaverConfig {
  public static final double FIELD_SIZE = 141.5;
  public static final PathConfig PATH_CONFIG = new PathConfig();
  public static final List<Zone> FIELD_OBSTACLES = Collections.emptyList();

  private WeaverConfig() {}

  public static void apply() {
    Weaver.setConfig(PATH_CONFIG);
    System.out.println("WeaverConfig: " + PATH_CONFIG + ", field size=" + FIELD_SIZE
      + ", field obstacles=" + FIELD_OBSTACLES.size());
  }
}
