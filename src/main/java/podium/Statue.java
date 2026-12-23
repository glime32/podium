package podium;

import com.destroystokyo.paper.profile.ProfileProperty;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.Objects;
import java.util.UUID;

/**
 * One player on a step. Looks at whoever comes close. When somebody else takes the place,
 * sinks into the step and comes back up as them.
 */
final class Statue {

    static final String TAG = "podium";
    private static final double SIZE = 1.9, SPEED = 0.13;
    private static final double SIGHT = 9;

    private final Plugin plugin;
    private final Store store;
    private final Location rest;
    private final boolean winner;
    private final float front;

    private Mannequin body;
    private UUID shown, wanted;
    private String wantedName;
    private Material hand = Material.AIR;
    private boolean free;
    private double depth;
    private float yaw, pitch;
    private int age;

    Statue(Plugin plugin, Store store, Location rest, boolean winner) {
        this.plugin = plugin;
        this.store = store;
        this.rest = rest;
        this.winner = winner;
        this.front = rest.getYaw();
    }

    /** @param place who should stand here, null for nobody */
    void show(Ranking.Place place, Material hand) {
        this.hand = hand;
        wanted = place == null ? null : place.id();
        wantedName = place == null ? null : place.name();
        if (body != null && body.isValid()) return;
        // comes up from the step if the place was free, simply stands there after a chunk load
        depth = free ? SIZE : 0;
        free = place == null;
        if (!free) spawn();
    }

    private void spawn() {
        yaw = front;
        pitch = 0;
        Location at = rest.clone().subtract(0, depth, 0);
        body = rest.getWorld().spawn(at, Mannequin.class, m -> {
            m.addScoreboardTag(TAG);
            m.setPersistent(false);
            m.setInvulnerable(true);
            m.setImmovable(true);
            m.setGravity(false);
            m.setSilent(true);
            m.setCollidable(false);
            m.setDescription(null);
            dress(m);
        });
        body.getScheduler().runAtFixedRate(plugin, t -> tick(), null, 1, 1);
    }

    private void dress(Mannequin m) {
        var profile = ResolvableProfile.resolvableProfile().uuid(wanted).name(wantedName);
        Store.Skin skin = store.skin(wanted);
        if (skin != null) profile.addProperty(new ProfileProperty("textures", skin.value(), skin.signature()));
        m.setProfile(profile.build());
        m.getEquipment().setItem(EquipmentSlot.HAND, ItemStack.of(hand));
        shown = wanted;
    }

    private void tick() {
        age++;
        boolean leaving = !Objects.equals(shown, wanted);
        if (!leaving && depth == 0) {
            look();
            return;
        }
        if (leaving && depth == 0) crumble();
        depth = leaving ? depth + SPEED : Math.max(0, depth - SPEED);
        if (depth >= SIZE) {
            if (wanted == null) {
                remove();
                free = true;
                return;
            }
            dress(body);
            yaw = front;
            pitch = 0;
        }
        Location at = rest.clone().subtract(0, depth, 0);
        at.setPitch(pitch);
        at.setYaw(yaw);
        body.teleportAsync(at);
        if (!leaving && depth == 0) arrived();
    }

    private void crumble() {
        BlockData step = rest.clone().subtract(0, 0.5, 0).getBlock().getBlockData();
        if (step.getMaterial().isAir()) return;
        rest.getWorld().spawnParticle(Particle.BLOCK, rest, 24, 0.35, 0.05, 0.35, 0, step);
        rest.getWorld().playSound(rest, step.getSoundGroup().getBreakSound(), SoundCategory.BLOCKS, 0.8f, 0.7f);
    }

    private void arrived() {
        crumble();
        if (!winner) return;
        rest.getWorld().playSound(rest, Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.BLOCKS, 0.7f, 0.8f);
        body.swingMainHand();
    }

    /** Only the head turns: the game keeps the body in place up to 50 degrees. */
    private void look() {
        if (age % 2 != 0 || !Bukkit.isOwnedByCurrentRegion(rest, 1)) return;
        Player near = null;
        double closest = SIGHT * SIGHT;
        for (Player p : rest.getNearbyPlayers(SIGHT)) {
            double d = p.getLocation().distanceSquared(rest);
            if (d < closest && p.getGameMode() != GameMode.SPECTATOR) {
                closest = d;
                near = p;
            }
        }
        float toYaw = front, toPitch = 0;
        if (near != null) {
            Vector v = near.getEyeLocation().toVector().subtract(rest.toVector()).subtract(new Vector(0, 1.62, 0));
            float side = wrap((float) Math.toDegrees(Math.atan2(-v.getX(), v.getZ())) - front);
            if (Math.abs(side) < 100) {
                toYaw = front + Math.clamp(side, -45, 45);
                toPitch = Math.clamp((float) -Math.toDegrees(Math.atan2(v.getY(), Math.hypot(v.getX(), v.getZ()))), -30, 35);
            }
        }
        float newYaw = yaw + Math.clamp((toYaw - yaw) * 0.35f, -9, 9), newPitch = pitch + Math.clamp((toPitch - pitch) * 0.35f, -6, 6);
        if (Math.abs(newYaw - yaw) > 0.2 || Math.abs(newPitch - pitch) > 0.2) {
            yaw = newYaw;
            pitch = newPitch;
            body.setRotation(yaw, pitch);
        }
        // swinging turns the body towards where the head looks, so only when that is the front
        if (winner && near != null && age % 160 == 0 && Math.abs(yaw - front) < 8) body.swingMainHand();
    }

    static float wrap(float degrees) {
        float d = degrees % 360;
        return d >= 180 ? d - 360 : d < -180 ? d + 360 : d;
    }

    boolean is(UUID entity) {
        return body != null && body.getUniqueId().equals(entity);
    }

    void remove() {
        if (body != null) body.remove();
        body = null;
    }
}
