package com.cumulativespmftks.input;

import java.math.BigInteger;
import java.nio.file.Path;
import java.util.Comparator;

/**
 * Natural numeric ordering for chunk filenames, so that {@code chunk_2.txt} sorts
 * before {@code chunk_10.txt} even though plain lexicographical ordering would not.
 *
 * <p>Filenames are compared run-by-run: consecutive digit runs are compared as
 * numbers (ignoring leading zeros), everything else is compared case-insensitively
 * as plain text.
 */
public final class ChunkOrdering {

    private ChunkOrdering() {
    }

    public static Comparator<Path> naturalNumericComparator() {
        return Comparator.comparing((Path p) -> p.getFileName().toString(), ChunkOrdering::compareNatural);
    }

    static int compareNatural(String a, String b) {
        int i = 0;
        int j = 0;
        while (i < a.length() && j < b.length()) {
            char ca = a.charAt(i);
            char cb = b.charAt(j);

            if (Character.isDigit(ca) && Character.isDigit(cb)) {
                int startI = i;
                int startJ = j;
                while (i < a.length() && Character.isDigit(a.charAt(i))) {
                    i++;
                }
                while (j < b.length() && Character.isDigit(b.charAt(j))) {
                    j++;
                }
                String numA = a.substring(startI, i);
                String numB = b.substring(startJ, j);

                int cmp = new BigInteger(numA).compareTo(new BigInteger(numB));
                if (cmp != 0) {
                    return cmp;
                }
                // Same numeric value (e.g. "01" vs "1"): prefer the shorter/plainer form deterministically.
                cmp = Integer.compare(numA.length(), numB.length());
                if (cmp != 0) {
                    return cmp;
                }
            } else {
                int cmp = Character.compare(Character.toLowerCase(ca), Character.toLowerCase(cb));
                if (cmp != 0) {
                    return cmp;
                }
                i++;
                j++;
            }
        }
        return (a.length() - i) - (b.length() - j);
    }
}
