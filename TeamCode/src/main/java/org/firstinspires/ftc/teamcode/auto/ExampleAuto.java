package org.firstinspires.ftc.teamcode.auto;

import static com.pedropathing.api.Paths.curve;
import static com.pedropathing.api.Paths.line;
import static com.pedropathing.ivy.commands.Commands.waitMs;

import java.util.Arrays;

import com.pedropathing.follower.Follower;
import com.pedropathing.math.Pose;
import com.qualcomm.robotcore.eventloop.opmode.Autonomous;
import com.skeletonarmy.marrow.zones.Point;
import com.skeletonarmy.marrow.zones.PolygonZone;

import org.firstinspires.ftc.teamcode.auto.utils.AutoOpMode;
import org.firstinspires.ftc.teamcode.utils.Robot;

@Autonomous(name = "Example Auto", group = "Auto")
public final class ExampleAuto extends AutoOpMode {
    public ExampleAuto() {
        super(ExampleAuto::createRoutine);
    }

    public static AutoBuilder createRoutine(Follower follower) {
        Pose start = Robot.DEFAULT_START_POSE;

        // Example of a "Tweak" - meant to be used for last-minute emergency tweaks to auto
        AutoBuilder.GoToCenter gtcConfig = new AutoBuilder.GoToCenter();
        gtcConfig.endPose = new Pose(70.75, 70.75, Math.PI/2);

        return new AutoBuilder(follower)
                .startAt(start)
                .then(waitMs(5000))
                .optimizedPath(gtcConfig.endPose)
                .optimizedPath(new Pose(30, 110, Math.PI))
                .optimizedPath(new Pose(120, 15, Math.PI), Arrays.asList(new PolygonZone(new Point(70.75, 70.75), 40.0, 6.0)));
    }
}
