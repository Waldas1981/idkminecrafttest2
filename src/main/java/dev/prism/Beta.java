package dev.prism;

import java.util.Random;

/**
 * Beta posterior over a boolean behaviour. Counts are discounted slowly so a
 * player can change habits mid-fight without the model staying stuck.
 */
final class Beta {

    private final double priorAlpha, priorBeta;
    private double alpha, beta;

    Beta(double priorAlpha, double priorBeta) {
        this.priorAlpha = priorAlpha;
        this.priorBeta = priorBeta;
        this.alpha = priorAlpha;
        this.beta = priorBeta;
    }

    void observe(boolean success) {
        if (success) alpha += 1;
        else beta += 1;
    }

    /** Pull the posterior back toward the prior; factor 1 keeps it untouched. */
    void decay(double factor) {
        alpha = priorAlpha + (alpha - priorAlpha) * factor;
        beta = priorBeta + (beta - priorBeta) * factor;
    }

    double mean() {
        double total = alpha + beta;
        return total <= 0 ? .5 : alpha / total;
    }

    double variance() {
        double total = alpha + beta;
        return alpha * beta / (total * total * (total + 1));
    }

    double sd() {
        return Math.sqrt(variance());
    }

    double lower(double z) {
        return clamp(mean() - z * sd());
    }

    double upper(double z) {
        return clamp(mean() + z * sd());
    }

    /** Exact-enough Beta draw: two Gamma(shape, 1) samples, normalised. */
    double sample(Random random) {
        double a = gamma(alpha, random), b = gamma(beta, random);
        double total = a + b;
        return total <= 0 ? mean() : a / total;
    }

    /** Marsaglia-Tsang. */
    static double gamma(double shape, Random random) {
        if (shape <= 0) return 0;
        if (shape < 1) {
            return gamma(shape + 1, random) * Math.pow(random.nextDouble(), 1 / shape);
        }
        double d = shape - 1.0 / 3, c = 1 / Math.sqrt(9 * d);
        while (true) {
            double x = random.nextGaussian(), v = 1 + c * x;
            if (v <= 0) continue;
            v = v * v * v;
            double u = random.nextDouble();
            if (Math.log(u) < .5 * x * x + d - d * v + d * Math.log(v)) return d * v;
        }
    }

    double alpha() {
        return alpha;
    }

    double beta() {
        return beta;
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }
}
