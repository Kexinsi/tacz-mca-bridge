package com.zhouk.taczmcabridge;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * 弓箭手开枪逻辑。
 *
 * <p>不编译依赖凡家物语和 TACZ，全部走反射，两边没装时这段代码安静地不做事。
 * 需要的东西只有两样：职业是 {@code mca:archer}，主手是 TACZ 的枪。
 */
final class ArcherGunTicker {
    /** 两发之间的最小间隔（tick）。 */
    private static final int SHOOT_INTERVAL = 8;
    /** 超过这个距离不开枪。 */
    private static final double MAX_RANGE = 24.0D;
    /** 瞄准时的转头速度。 */
    private static final float TURN_SPEED = 30.0F;

    private static final Map<UUID, Long> LAST_SHOT = new HashMap<>();

    private static Class<?> villagerClass;
    private static Class<?> gunOperatorClass;
    private static Class<?> gunItemClass;
    private static Method fromLivingEntity;
    private static Method drawMethod;
    private static Method aimMethod;
    private static Method shootMethod;
    private static boolean resolved;
    private static boolean available;

    private ArcherGunTicker() {
    }

    private static void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        try {
            villagerClass = Class.forName("net.conczin.mca.entity.VillagerEntityMCA");
            gunOperatorClass = Class.forName("com.tacz.guns.api.entity.IGunOperator");
            gunItemClass = Class.forName("com.tacz.guns.api.item.IGun");
            fromLivingEntity = gunOperatorClass.getMethod("fromLivingEntity", LivingEntity.class);
            drawMethod = gunOperatorClass.getMethod("draw", Supplier.class);
            aimMethod = gunOperatorClass.getMethod("aim", boolean.class);
            shootMethod = gunOperatorClass.getMethod("shoot", Supplier.class, Supplier.class);
            available = true;
        } catch (Throwable ignored) {
            available = false;
        }
    }

    static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity living)) {
            return;
        }
        if (!(living.level() instanceof ServerLevel level)) {
            return;
        }
        resolve();
        if (!available || !villagerClass.isInstance(living)) {
            return;
        }
        if (!(living instanceof Mob mob)) {
            return;
        }
        if (!isArcher(living)) {
            return;
        }
        ItemStack held = living.getMainHandItem();
        if (held.isEmpty() || !gunItemClass.isInstance(held.getItem())) {
            return;
        }
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) {
            return;
        }
        if (living.distanceToSqr(target) > MAX_RANGE * MAX_RANGE) {
            return;
        }

        long now = level.getGameTime();
        long last = LAST_SHOT.getOrDefault(living.getUUID(), 0L);
        if (now - last < SHOOT_INTERVAL) {
            return;
        }
        if (!living.getSensing().hasLineOfSight(target)) {
            return;
        }
        LAST_SHOT.put(living.getUUID(), now);

        living.getLookControl().setLookAt(target, TURN_SPEED, TURN_SPEED);
        float pitch = pitchTo(living, target);
        float yaw = yawTo(living, target);

        try {
            Object operator = fromLivingEntity.invoke(null, living);
            if (operator == null) {
                return;
            }
            drawMethod.invoke(operator, (Supplier<ItemStack>) () -> held);
            aimMethod.invoke(operator, true);
            Supplier<Float> pitchSupplier = () -> pitch;
            Supplier<Float> yawSupplier = () -> yaw;
            shootMethod.invoke(operator, pitchSupplier, yawSupplier);
        } catch (Throwable ignored) {
            // 枪在冷却、没子弹或者 TACZ 内部拒绝时都走这里，下一轮再试
        }
    }

    private static boolean isArcher(LivingEntity living) {
        try {
            Method getProfession = living.getClass().getMethod("getProfession");
            Object profession = getProfession.invoke(living);
            if (!(profession instanceof VillagerProfession value)) {
                return false;
            }
            var key = BuiltInRegistries.VILLAGER_PROFESSION.getKey(value);
            return key != null && "mca:archer".equals(key.toString());
        } catch (Throwable throwable) {
            return false;
        }
    }

    private static float pitchTo(LivingEntity shooter, LivingEntity target) {
        Vec3 eye = shooter.getEyePosition();
        Vec3 aim = target.getEyePosition();
        double dx = aim.x - eye.x;
        double dy = aim.y - eye.y;
        double dz = aim.z - eye.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        return (float) (-Math.atan2(dy, horizontal) * 180.0D / Math.PI);
    }

    private static float yawTo(LivingEntity shooter, LivingEntity target) {
        Vec3 eye = shooter.getEyePosition();
        Vec3 aim = target.getEyePosition();
        return (float) (Math.atan2(aim.z - eye.z, aim.x - eye.x) * 180.0D / Math.PI) - 90.0F;
    }
}
