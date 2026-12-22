package bg.bulnao.trbg.kernel;

/** Споделен помощник за {@link BgNationalIdentifiers}/{@link BgCompanyIdentifiers} — и двата
 * носеха byte-for-byte идентично тяло преди (виж код ревюто от 2026-09-05). */
final class BgDigits {

    private BgDigits() {
    }

    static int[] toIntArray(String s) {
        int[] d = new int[s.length()];
        for (int i = 0; i < s.length(); i++) {
            d[i] = s.charAt(i) - '0';
        }
        return d;
    }
}
