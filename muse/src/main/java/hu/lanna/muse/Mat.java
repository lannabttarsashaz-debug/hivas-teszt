package hu.lanna.muse;

/** Kis számolós segédek a mozgásokhoz. */
final class Mat {
    private Mat() { }

    static float sin(double v) { return (float) Math.sin(v); }
    static float cos(double v) { return (float) Math.cos(v); }
    static float hatar(float v) { return v < 0 ? 0 : v > 1 ? 1 : v; }

    /** Lágyan induló és lágyan megálló 0..1. */
    static float lagy(float v) { v = hatar(v); return v * v * (3 - 2 * v); }

    /** Beúszás az elején, kiúszás a végén. */
    static float ivel(float p, float be, float ki) { return Math.min(hatar(p / be), hatar((1 - p) / ki)); }

    /** Ál-véletlen 0..1, ugyanarra a bemenetre mindig ugyanaz. */
    static float zaj(int i, int k, float mag) {
        double v = Math.sin(i * 12.9898 + k * 78.233 + mag) * 43758.5453;
        return (float) (v - Math.floor(v));
    }
}
