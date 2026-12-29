/*
 * Copyright 2024 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Changed by Team Sloth: three shapes of MaterialShapes.kt, rewritten in Java for JavaFX.
 */
package View.material;

import java.util.ArrayList;
import java.util.List;

import javafx.geometry.Point2D;
import javafx.scene.shape.ArcTo;
import javafx.scene.shape.ClosePath;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;

/**
 * Material 3 Expressive's decorative shapes. Each one is a polygon with rounded corners, drawn
 * around the point (0, 0); the corner positions and radii are Google's (see THIRD_PARTY.md). The
 * colour comes from the stylesheet.
 */
public final class MaterialShapes {

    private static final double COOKIE_INNER_RADIUS = 0.8;
    private static final double COOKIE_ROUNDING = 0.5;
    private static final Point2D CENTRE = new Point2D(0.5, 0.5);

    /** A corner of the polygon and how strongly it is rounded, before the shape is scaled. */
    private record Corner(Point2D point, double radius) {
    }

    private MaterialShapes() {
    }

    /**
     * Returns a cookie: a circle with a wavy edge.
     *
     * @param waves    how many waves the edge has; Material uses 7, 9 and 12
     * @param diameter the diameter, wave tops included
     */
    public static Path cookie(int waves, double diameter) {
        List<Corner> corners = new ArrayList<>();
        for (int i = 0; i < waves * 2; i++) {
            double radius = i % 2 == 0 ? 1 : COOKIE_INNER_RADIUS;
            corners.add(new Corner(onCircle(-Math.PI / 2 + Math.PI * i / waves, radius), COOKIE_ROUNDING));
        }
        return rounded(corners, diameter);
    }

    /** Returns a clover with four leaves of the given diameter. */
    public static Path clover(double diameter) {
        return rounded(mirrored(4, new Corner(new Point2D(0.500, 0.074), 0),
                new Corner(new Point2D(0.725, -0.099), 0.476)), diameter);
    }

    /** Returns a flower with eight petals of the given diameter. */
    public static Path flower(double diameter) {
        return rounded(mirrored(8, new Corner(new Point2D(0.370, 0.187), 0),
                new Corner(new Point2D(0.416, 0.049), 0.381),
                new Corner(new Point2D(0.479, 0.001), 0.095)), diameter);
    }

    /**
     * Repeats a few corners around the centre, every second time mirrored, so a few points describe
     * the whole shape.
     */
    private static List<Corner> mirrored(int repeats, Corner... part) {
        int sections = repeats * 2;
        double sectionAngle = 2 * Math.PI / sections;
        double firstAngle = angle(part[0]);
        List<Corner> corners = new ArrayList<>();
        for (int section = 0; section < sections; section++) {
            boolean mirror = section % 2 == 1;
            for (int index = 0; index < part.length; index++) {
                Corner corner = part[mirror ? part.length - 1 - index : index];
                // The first corner lies on the mirror line, so the mirrored half doesn't repeat it
                if (mirror && corner == part[0]) {
                    continue;
                }
                double within = mirror ? sectionAngle - angle(corner) + 2 * firstAngle : angle(corner);
                double distance = corner.point().distance(CENTRE);
                corners.add(new Corner(onCircle(sectionAngle * section + within, distance), corner.radius()));
            }
        }
        return corners;
    }

    /** Draws the polygon with an arc at every rounded corner, scaled to the diameter. */
    private static Path rounded(List<Corner> corners, double diameter) {
        int count = corners.size();
        // How far from each corner its arc would start, if it had all the room it wants
        double[] cuts = new double[count];
        double[] halfAngleTangents = new double[count];
        for (int i = 0; i < count; i++) {
            Point2D corner = corners.get(i).point();
            Point2D previous = corners.get((i + count - 1) % count).point();
            Point2D next = corners.get((i + 1) % count).point();
            halfAngleTangents[i] = Math.tan(Math.toRadians(corner.angle(previous, next)) / 2);
            cuts[i] = corners.get(i).radius() / halfAngleTangents[i];
        }
        // Two arcs that don't fit on the side between them share it in proportion
        double[] fitting = cuts.clone();
        for (int i = 0; i < count; i++) {
            int next = (i + 1) % count;
            double side = corners.get(i).point().distance(corners.get(next).point());
            double wanted = cuts[i] + cuts[next];
            if (wanted > side) {
                fitting[i] = Math.min(fitting[i], cuts[i] * side / wanted);
                fitting[next] = Math.min(fitting[next], cuts[next] * side / wanted);
            }
        }
        double scale = 0;
        List<Point2D> starts = new ArrayList<>();
        List<Point2D> ends = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Point2D corner = corners.get(i).point();
            starts.add(towards(corner, corners.get((i + count - 1) % count).point(), fitting[i]));
            ends.add(towards(corner, corners.get((i + 1) % count).point(), fitting[i]));
        }
        for (int i = 0; i < count; i++) {
            scale = Math.max(scale, farthest(corners.get(i).point(), starts.get(i), ends.get(i),
                    fitting[i] * halfAngleTangents[i]));
        }
        scale = diameter / 2 / scale;

        Path path = new Path();
        path.setStroke(null);
        path.getElements().add(new MoveTo(starts.get(0).getX() * scale, starts.get(0).getY() * scale));
        for (int i = 0; i < count; i++) {
            Point2D start = starts.get(i);
            Point2D end = ends.get(i);
            if (i > 0) {
                path.getElements().add(new LineTo(start.getX() * scale, start.getY() * scale));
            }
            double radius = fitting[i] * halfAngleTangents[i] * scale;
            if (radius > 0) {
                Point2D corner = corners.get(i).point();
                boolean clockwise = corner.subtract(start).crossProduct(end.subtract(corner)).getZ() > 0;
                path.getElements().add(new ArcTo(radius, radius, 0, end.getX() * scale, end.getY() * scale,
                        false, clockwise));
            }
        }
        path.getElements().add(new ClosePath());
        return path;
    }

    /** The largest distance from (0, 0) that a corner's arc, or its ends, can reach. */
    private static double farthest(Point2D corner, Point2D start, Point2D end, double radius) {
        double ends = Math.max(start.magnitude(), end.magnitude());
        Point2D middle = start.midpoint(end);
        double halfChord = start.distance(end) / 2;
        if (radius == 0 || halfChord == 0) {
            return ends;
        }
        // The arc's top lies between the chord's middle and the corner
        double height = radius - Math.sqrt(Math.max(0, radius * radius - halfChord * halfChord));
        return Math.max(ends, towards(middle, corner, height).magnitude());
    }

    private static Point2D towards(Point2D from, Point2D to, double distance) {
        return from.add(to.subtract(from).normalize().multiply(distance));
    }

    private static Point2D onCircle(double angle, double radius) {
        return new Point2D(Math.cos(angle) * radius, Math.sin(angle) * radius);
    }

    private static double angle(Corner corner) {
        return Math.atan2(corner.point().getY() - CENTRE.getY(), corner.point().getX() - CENTRE.getX());
    }
}
