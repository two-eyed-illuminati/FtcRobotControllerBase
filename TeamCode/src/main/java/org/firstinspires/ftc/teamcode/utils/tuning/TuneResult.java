package org.firstinspires.ftc.teamcode.utils.tuning;

import java.util.Locale;

//Everything the stages measured, computed or checked
public class TuneResult {
  public double positionNoise;
  public double velocityNoise;
  public double loopMean;
  public double loopJitter;
  public double battery;

  public double v0;
  public double kS;
  public double kV;
  public double kA;
  public double tau;
  public double td;
  public double fitR2;
  public double topSpeed;

  public double pu;
  public double ku;
  public double gRe;
  public double gIm;
  public double relayAmplitude;
  public int relayCycles;

  public double kP;
  public double kD;
  public double r;
  public double phaseMarginDeg;
  public int backoffs;
  public boolean verified;
  public double verifyOvershoot;
  public double verifySettle;
  public double holdTarget;

  public String snippet() {
    return String.format(Locale.US, "new Controller(%.4g, %.4g, %.4g, %.4g)", kS, kV, kP, kD);
  }

  public String summary() {
    return String.format(Locale.US,
        "kS=%.3g kV=%.3g kA=%.3g tau=%.3gs Td=%.3gs R2=%.4f | relay Pu=%.3gs Ku=%.3g amp=%.3g cycles=%d"
            + " | kP=%.4g kD=%.4g r=%.2f pm=%.0f backoffs=%d verified=%b overshoot=%.3g settle=%.3gs",
        kS, kV, kA, tau, td, fitR2, pu, ku, relayAmplitude, relayCycles,
        kP, kD, r, phaseMarginDeg, backoffs, verified, verifyOvershoot, verifySettle);
  }
}
