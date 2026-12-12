package dev.prism;

import java.nio.file.Files;
import java.util.Arrays;

public final class ProfileTest {

    static void check(boolean condition) {
        if (!condition) throw new AssertionError();
    }

    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("prism-test");
        var file = dir.resolve("profile.properties");
        try {
            Profile p = new Profile(file);
            check(p.enabled.isEmpty() && p.selected == null && p.auto);
            int[] counts = new int[4];
            for (Move move : Move.values()) {
                counts[move.section]++;
                p.toggle(move);
                check(p.enabled.contains(move));
                if (move.passive()) check(p.selected == null);
                else check(p.selected == move);
                p.toggle(move);
                check(p.enabled.isEmpty() && p.selected == null);
            }
            check(Arrays.equals(counts, new int[] { 8, 8, 5, 10 }));
            p.toggle(Move.BLAST);
            p.toggle(Move.DOUBLE);
            p.toggle(Move.ESCAPE);
            check(p.nextAfter(Move.ESCAPE) == Move.DOUBLE);
            check(p.nextAfter(Move.DOUBLE) == Move.ESCAPE && p.selected == Move.ESCAPE);
            p.cycle();
            check(p.selected == Move.DOUBLE);
            p.toggle(Move.DOUBLE);
            check(p.selected == Move.ESCAPE);
            p.variation = 0;
            p.delay = 4;
            check(p.waitTicks() == 4 && p.save());
            check(new Profile(file).auto);
            p.auto = false;
            check(p.save());
            Profile copy = new Profile(file);
            check(!copy.auto);
            check(copy.enabled.equals(p.enabled) && copy.selected == p.selected && copy.waitTicks() == 4);
            Files.writeString(file, "delay=-1\nvariation=999\nBLAST=true\nselected=BLAST\n");
            copy = new Profile(file);
            check(!copy.auto && copy.nextAfter(null) == null);
            check(copy.selected == null && copy.delay == 1 && copy.variation == 5);
            for (int i = 0; i < 2000; i++) {
                int t = copy.waitTicks();
                check(t >= 1 && t <= 6);
            }
            System.out.println("Profile tests passed");
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(dir);
        }
    }
}
