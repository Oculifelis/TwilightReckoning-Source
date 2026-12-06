package dev.twilightreckoning.boss;

/**
 * Client-side timing for a boss's synced move number. The server only sends which move is running; this remembers
 * when the client first saw it change and which move came before, so the model can ease into a pose and out of the
 * last one.
 */
public final class AnimClock {
    private int current = -1;
    private int previous;
    private int start;
    private int prevStart;

    /** Called every client tick with the synced value. */
    public void tick(int anim, int tickCount) {
        if (anim != current) {
            previous = current < 0 ? anim : current;
            prevStart = start;
            current = anim;
            start = tickCount;
        }
    }

    public int current() {
        return Math.max(current, 0);
    }

    public int previous() {
        return previous;
    }

    /** Ticks since the current move began, with partial tick. */
    public float time(int tickCount, float partialTick) {
        return tickCount - start + partialTick;
    }

    /** How long the previous move ran before the current one began. */
    public int previousLength() {
        return start - prevStart;
    }
}
