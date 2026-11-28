package org.firstinspires.ftc.teamcode.utils.tuning;

import com.acmerobotics.dashboard.config.Config;

//Tuner defaults shared by every mechanism. Position values are in the mechanism's units (e.g. degrees).
@Config
public class TuneConfig {
  //Preflight and safety
  public static double preflightSeconds = 0.6;
  public static double minBatteryVolts = 11.5;
  public static double abortBatteryVolts = 9;
  public static double loopStallSeconds = 0.25;
  public static double totalTimeoutSeconds = 120;
  public static double limitMargin = 2;
  public static double stallSeconds = 1;

  //Motion detection
  public static double motionTicks = 3;
  public static double motionTicksPerSecond = 20;

  //Breakaway
  public static double breakawayRatePosition = 0.5;
  public static double breakawayRateVelocity = 0.25;
  public static double restSeconds = 0.3;
  public static double restTimeoutSeconds = 10;

  //Identify (staircase)
  public static int levels = 6;
  public static double holdTaus = 5;
  public static double maxHoldSeconds = 15;
  public static double bottomFactor = 1.5;
  public static double minFitR2 = 0.98;

  //Relay
  public static double relayVoltsPosition = 2;
  public static double relayVoltsVelocity = 3;
  public static double relaySecondsPosition = 3;
  public static double relaySecondsVelocity = 2.5;
  public static double spinUpTimeoutSeconds = 4;
  public static double relayRoom = 10;
  public static int minCycles = 3;

  //Gain rules (see the plan page, "Relay tune")
  public static double rPosition = 0.9;
  public static double phaseMarginDeg = 60;
  public static double rVelocity = 0.4;

  //Verify and back-off
  public static double verifyStep = 10;
  public static double verifySeconds = 1.5;
  public static double verifyBand = 1;
  public static double overshootLimit = 2;
  public static double velocityBandFraction = 0.01;
  public static double velocityOvershootFraction = 0.02;
  public static double velocityPreStepFraction = 0.9;
  public static double velocityPreStepSeconds = 1;
  public static double saturationLimit = 0.3;
  public static int maxBackoffs = 2;
  public static double backoffPhaseDeg = 10;
  public static double backoffR = 0.85;
  public static double backoffRVelocity = 0.7;
}
