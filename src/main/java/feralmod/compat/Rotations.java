package feralmod.compat;
import dev.phonk.Phonk;
import dev.phonk.event.impl.network.PacketEvent;
import dev.phonk.event.system.Subscribe;
import dev.phonk.util.network.PostGate;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import java.util.ArrayDeque;
public final class Rotations {
    public static float serverYaw, serverPitch;
    private static final ArrayDeque<Job> jobs = new ArrayDeque<>();
    private record Job(float yaw, float pitch, Runnable callback, long deadline) {}
    private static final Rotations INSTANCE = new Rotations();
    private static boolean subscribed;
    private static int generation;
    public static void rotate(double yaw, double pitch, int priority, Runnable callback) {
        if (!subscribed) { dev.phonk.util.traits.Util.EVENT_BUS.register(INSTANCE); subscribed = true; }
        if (!jobs.isEmpty()) throw new IllegalStateException("A placement rotation is already pending");
        jobs.add(new Job((float)yaw, (float)pitch, callback, System.nanoTime()+2_000_000_000L));
        var request = new dev.phonk.manager.RotationRequest("feralmod-placement", priority, (float)yaw, (float)pitch, dev.phonk.manager.RotationRequest.Mode.MOTION, true, true);
        request.immediate = true;
        Phonk.portRotationManager.submit(request);
    }
    public static void cancel() { generation++; jobs.clear(); if (Phonk.portRotationManager != null) Phonk.portRotationManager.cancel("feralmod-placement"); }
    @Subscribe private void tick(dev.phonk.event.impl.ClientTickEvent event) {
        if (!jobs.isEmpty() && System.nanoTime() >= jobs.peek().deadline) {
            Job expired = jobs.remove();
            Phonk.portRotationManager.cancel("feralmod-placement");
            serverYaw = Float.NaN; serverPitch = Float.NaN;
            expired.callback.run();
        }
    }
    @Subscribe private void sent(PacketEvent.Sent event) {
        if (!(event.getPacket() instanceof PlayerMoveC2SPacket move) || !move.changesLook() || jobs.isEmpty()) return;
        Job job = jobs.peek();
        float yaw = move.getYaw(0), pitch = move.getPitch(0);
        if (Math.abs(net.minecraft.util.math.MathHelper.wrapDegrees(yaw-job.yaw)) > .1f || Math.abs(pitch-job.pitch) > .1f) return;
        jobs.remove(); serverYaw = yaw; serverPitch = pitch;
        int token = generation;
        MinecraftClient.getInstance().execute(() -> {
            if (token != generation) return;
            if (PostGate.get().hasServerRotation()) { serverYaw = PostGate.get().serverYaw(); serverPitch = PostGate.get().serverPitch(); }
            try { job.callback.run(); }
            finally { Phonk.portRotationManager.cancel("feralmod-placement"); }
        });
    }
}
