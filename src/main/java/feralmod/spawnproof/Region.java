package feralmod.spawnproof;

/** Inclusive support-block bounds. Arithmetic stays wide even for large selections. */
public record Region(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
    public static Region between(int x1, int y1, int z1, int x2, int y2, int z2) {
        return new Region(Math.min(x1, x2), Math.min(y1, y2), Math.min(z1, z2),
            Math.max(x1, x2), Math.max(y1, y2), Math.max(z1, z2));
    }

    public boolean contains(int x, int y, int z) {
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    public long volume() {
        return Math.multiplyExact(Math.multiplyExact((long) maxX - minX + 1, (long) maxY - minY + 1), (long) maxZ - minZ + 1);
    }
}
