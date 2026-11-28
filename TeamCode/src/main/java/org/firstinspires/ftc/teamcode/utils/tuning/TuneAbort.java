package org.firstinspires.ftc.teamcode.utils.tuning;

public class TuneAbort extends RuntimeException {
  public TuneAbort(String reason) {
    super(reason);
  }
}
