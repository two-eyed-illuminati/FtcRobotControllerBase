package org.firstinspires.ftc.teamcode.TeleOp.utils;

import com.pedropathing.ivy.Scheduler;
import com.qualcomm.robotcore.eventloop.opmode.OpMode;

import org.firstinspires.ftc.teamcode.utils.Robot;

public abstract class TeleOpMode extends OpMode {
  @Override
  public final void init() {
    Robot.init(hardwareMap, telemetry);
  }

  @Override
  public final void init_loop() {
    Robot.initLoop(gamepad1);
  }

  @Override
  public final void loop() {
    Robot.loop();
    onLoop();
    Robot.telemetry.update();
    Scheduler.execute();
  }

  @Override
  public final void stop() {
    onStop();
    Scheduler.reset();
  }

  protected void onLoop() {
  }

  protected void onStop() {
  }
}
