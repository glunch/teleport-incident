package glunch.tpincident;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

record Destination(double minX, double maxX, double minZ, double maxZ) {
    static final Codec<Destination> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.DOUBLE.fieldOf("min_x").forGetter(Destination::minX),
        Codec.DOUBLE.fieldOf("max_x").forGetter(Destination::maxX),
        Codec.DOUBLE.fieldOf("min_z").forGetter(Destination::minZ),
        Codec.DOUBLE.fieldOf("max_z").forGetter(Destination::maxZ)
    ).apply(i, Destination::new));

    private static final Pattern NUMBER = Pattern.compile("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)");

    Destination {
        if (minX > maxX) { double a = minX; minX = maxX; maxX = a; }
        if (minZ > maxZ) { double a = minZ; minZ = maxZ; maxZ = a; }
        if (!(minX >= -Incident.LIMIT && maxX <= Incident.LIMIT &&
              minZ >= -Incident.LIMIT && maxZ <= Incident.LIMIT)) {
            throw new IllegalArgumentException("The boundaries extend beyond the world");
        }
    }

    static Destination parse(String input) {
        String[] parts = input.strip().split("\\s*,\\s*|\\s+", -1);
        if (parts.length != 4) throw new IllegalArgumentException("Four coordinates are expected: x1 x2 z1 z2");
        double[] v = new double[4];
        for (int i = 0; i < v.length; i++) {
            if (!NUMBER.matcher(parts[i]).matches()) throw new IllegalArgumentException("A number is expected");
            v[i] = Double.parseDouble(parts[i]);
        }
        return new Destination(v[0], v[1], v[2], v[3]);
    }

    double randomX() { return sample(minX, maxX); }
    double randomZ() { return sample(minZ, maxZ); }

    private static double sample(double min, double max) {
        return min == max ? min : ThreadLocalRandom.current().nextDouble(min, max);
    }
}
