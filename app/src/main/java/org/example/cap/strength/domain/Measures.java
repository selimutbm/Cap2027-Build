package org.example.cap.strength.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.Locale;

public final class Measures {
    private static volatile char decimal=',';
    public static void setDecimal(char value){decimal=value;}
    public enum Profile {
        LOADED("Charge et répétitions", true, true, false, false),
        BODY("Poids du corps", false, true, false, false),
        WEIGHTED("Poids du corps lesté", true, true, false, false),
        ASSISTED("Poids du corps assisté", true, true, false, false),
        REPS("Répétitions seules", false, true, false, false),
        TIME("Durée", false, false, true, false),
        DISTANCE("Distance et durée", false, false, true, true);

        public final String label;
        public final boolean load, reps, time, distance;
        Profile(String label, boolean load, boolean reps, boolean time, boolean distance) {
            this.label = label; this.load = load; this.reps = reps;
            this.time = time; this.distance = distance;
        }
        @Override public String toString() { return label; }
    }

    public enum Kind {
        WORK("Normale"), WARMUP("Échauffement"), DROP("Drop set"), FAILURE("Échec");
        private final String label;
        Kind(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }

    public record Set(Long grams, Integer reps, Long millis, Long millimeters, Long bodyGrams,
                      Integer rpeTenths, Integer rir) {
        public Set {
            check(grams, 0, 5_000_000L);
            check(reps, 0, 10_000);
            check(millis, 0, 86_400_000L);
            check(millimeters, 0, 1_000_000_000L);
            check(bodyGrams, 1, 1_000_000L);
            check(rpeTenths, 0, 100);
            check(rir, 0, 100);
        }

        public boolean complete(Profile profile) {
            return (!profile.load || grams != null)
                    && (!profile.reps || reps != null && reps > 0)
                    && (!profile.time || millis != null && millis > 0)
                    && (!profile.distance || millimeters != null && millimeters > 0);
        }

        public boolean compatible(Profile profile) {
            return (profile.load || grams == null) && (profile.reps || reps == null)
                    && (profile.time || millis == null) && (profile.distance || millimeters == null);
        }
    }

    private static void check(Number value, long min, long max) {
        if (value != null && (value.longValue() < min || value.longValue() > max))
            throw new IllegalArgumentException("Mesure hors limites");
    }

    public static final Set EMPTY = new Set(null, null, null, null, null, null, null);
    private static final BigDecimal GRAMS_PER_LB = new BigDecimal("453.59237");

    private Measures() {}

    public static String fold(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT).trim();
    }

    public static Long scaled(String text, BigDecimal scale) {
        if (text.trim().isEmpty()) return null;
        String number = text.trim().replace(',', '.');
        if (!number.matches("[0-9]{1,10}(\\.[0-9]{1,8})?"))
            throw new IllegalArgumentException("Nombre invalide");
        return new BigDecimal(number).multiply(scale).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    public static Integer integer(String text) {
        if (text.trim().isEmpty()) return null;
        if (!text.trim().matches("[0-9]{1,5}")) throw new IllegalArgumentException("Entier attendu");
        return Integer.parseInt(text.trim());
    }

    public static Long grams(String text, boolean pounds) {
        return scaled(text, pounds ? GRAMS_PER_LB : BigDecimal.valueOf(1000));
    }

    public static String weight(Long grams, boolean pounds) {
        return format(grams, pounds ? GRAMS_PER_LB : BigDecimal.valueOf(1000), 3);
    }

    public static String format(Long value, BigDecimal scale, int places) {
        return value == null ? "" : BigDecimal.valueOf(value).divide(scale, places, RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString().replace('.', decimal);
    }
}
