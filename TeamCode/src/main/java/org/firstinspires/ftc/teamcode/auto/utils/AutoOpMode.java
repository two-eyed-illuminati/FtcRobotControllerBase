package org.firstinspires.ftc.teamcode.auto.utils;

import com.pedropathing.follower.Follower;
import com.pedropathing.ivy.Command;
import com.pedropathing.ivy.Scheduler;
import com.qualcomm.robotcore.eventloop.opmode.OpMode;

import org.firstinspires.ftc.teamcode.auto.AutoBuilder;
import org.firstinspires.ftc.teamcode.utils.Robot;

import java.util.function.Function;

public abstract class AutoOpMode extends OpMode {
    private final Function<Follower, AutoBuilder> routineFactory;

    private Command routine;

    protected AutoOpMode(
            Function<Follower, AutoBuilder> routineFactory
    ) {
        this.routineFactory = routineFactory;
    }

    @Override
    public final void init() {
        Robot.init(hardwareMap, telemetry, getClass().getSimpleName());
    }

    @Override
    public final void init_loop() {
        Robot.initLoop(gamepad1);
    }

    @Override
    public final void start() {
        routine = routineFactory.apply(Robot.follower).build();
        Scheduler.schedule(routine);
    }

    @Override
    public final void loop() {
        Robot.loop(gamepad1, gamepad2);
        Robot.telemetry.update();
        Scheduler.execute();
    }

    @Override
    public final void stop() {
        Scheduler.reset();
        Robot.closeRunLog();
    }
}
