package minefantasy.mf2.block.tileentity;

import java.util.ArrayDeque;
import java.util.Random;

import net.minecraft.tileentity.TileEntity;

import minefantasy.mf2.api.helpers.Tiles;

/** A stroke crosses adjacent stations of the same kind. The station's cooldown breaks loops. */
final class BellowsPulse<T extends TileEntity> {

    static final int COOLDOWN = 5;

    interface Receiver<T> {

        boolean pump(T station, float power);
    }

    private final T station;
    private final float power;

    private BellowsPulse(T station, float power) {
        this.station = station;
        this.power = power;
    }

    static <T extends TileEntity> void spread(T origin, Class<T> type, float power, Receiver<T> receiver) {
        if (origin.getWorldObj() == null || !Float.isFinite(power) || power <= 0) return;
        ArrayDeque<BellowsPulse<T>> pending = new ArrayDeque<>();
        pending.push(new BellowsPulse<>(origin, power));
        while (!pending.isEmpty()) {
            BellowsPulse<T> pulse = pending.pop();
            if (!receiver.pump(pulse.station, pulse.power)) continue;
            // Stack order preserves the original west, north, south, east traversal.
            pulse.push(pending, type, 1, 0);
            pulse.push(pending, type, 0, 1);
            pulse.push(pending, type, 0, -1);
            pulse.push(pending, type, -1, 0);
        }
    }

    private void push(ArrayDeque<BellowsPulse<T>> pending, Class<T> type, int dx, int dz) {
        int x = station.xCoord + dx;
        int z = station.zCoord + dz;
        if (!station.getWorldObj().blockExists(x, station.yCoord, z)) return;
        T next = Tiles.get(station.getWorldObj(), x, station.yCoord, z, type);
        if (next != null) pending.push(new BellowsPulse<>(next, power * 0.9F));
    }

    static void flames(TileEntity tile, Random rand, int count) {
        for (int i = 0; i < count; i++) {
            tile.getWorldObj().spawnParticle(
                    "flame",
                    tile.xCoord + rand.nextDouble() * 0.8D + 0.1D,
                    tile.yCoord + 0.4D,
                    tile.zCoord + rand.nextDouble() * 0.8D + 0.1D,
                    0,
                    0.01,
                    0);
        }
    }
}
