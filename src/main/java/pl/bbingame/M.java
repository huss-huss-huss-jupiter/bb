package pl.bbingame;

/** Minimalna macierz 4x4 (row-major) do transformacji modelu i kamery. */
public final class M {
    public final double[] a = new double[16];

    public static M id() {
        M m = new M();
        m.a[0] = m.a[5] = m.a[10] = m.a[15] = 1;
        return m;
    }

    public static M t(double x, double y, double z) {
        M m = id();
        m.a[3] = x;
        m.a[7] = y;
        m.a[11] = z;
        return m;
    }

    public static M s(double x, double y, double z) {
        M m = id();
        m.a[0] = x;
        m.a[5] = y;
        m.a[10] = z;
        return m;
    }

    public static M rx(double deg) {
        double r = Math.toRadians(deg), c = Math.cos(r), s = Math.sin(r);
        M m = id();
        m.a[5] = c;
        m.a[6] = -s;
        m.a[9] = s;
        m.a[10] = c;
        return m;
    }

    public static M ry(double deg) {
        double r = Math.toRadians(deg), c = Math.cos(r), s = Math.sin(r);
        M m = id();
        m.a[0] = c;
        m.a[2] = s;
        m.a[8] = -s;
        m.a[10] = c;
        return m;
    }

    public static M rz(double deg) {
        double r = Math.toRadians(deg), c = Math.cos(r), s = Math.sin(r);
        M m = id();
        m.a[0] = c;
        m.a[1] = -s;
        m.a[4] = s;
        m.a[5] = c;
        return m;
    }

    /** this * o */
    public M mul(M o) {
        M r = new M();
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) {
                double s = 0;
                for (int k = 0; k < 4; k++) s += a[i * 4 + k] * o.a[k * 4 + j];
                r.a[i * 4 + j] = s;
            }
        }
        return r;
    }

    public double[] p(double x, double y, double z) {
        return new double[]{
                a[0] * x + a[1] * y + a[2] * z + a[3],
                a[4] * x + a[5] * y + a[6] * z + a[7],
                a[8] * x + a[9] * y + a[10] * z + a[11]
        };
    }

    /** Blockbench: obrót kości/kostek, X stosowany jako pierwszy. */
    public static M eulerZYX(double x, double y, double z) {
        return rz(z).mul(ry(y)).mul(rx(x));
    }

    /** Minecraft display: rotationXYZ. */
    public static M eulerXYZ(double x, double y, double z) {
        return rx(x).mul(ry(y)).mul(rz(z));
    }
}
