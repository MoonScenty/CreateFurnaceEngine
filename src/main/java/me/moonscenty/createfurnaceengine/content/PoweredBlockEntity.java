package me.moonscenty.createfurnaceengine.content;

import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Shared generator logic for blocks driven by a {@link FurnaceEngineBlock}. */
public abstract class PoweredBlockEntity extends GeneratingKineticBlockEntity {
    private BlockPos engineOffset;
    private float generatedSpeed;
    private float generatedCapacity;

    // Share of the remaining speed difference the drawn rotation makes up each tick. Slow enough to
    // blend one warm-up step into the next, quick enough to settle within seconds of the last one.
    private static final float VISUAL_EASING = 1 / 16f;
    private static final float VISUAL_SNAP_RPM = 0.05f;

    // Client only, so neither saved nor synced. Angles are in degrees.
    private boolean visualStarted;
    private float visualSpeed;
    private float visualAngle;
    private float lastVisualAngle;

    public PoweredBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    @Override
    public void tick() {
        super.tick();
        if (level.isClientSide) tickVisualAngle();
    }

    // Create derives a kinetic block's angle from world time multiplied by its current speed. That
    // holds while the speed does, but any change rescales all of the time already elapsed, so the
    // angle leaps by an arbitrary amount. The warm-up changes speed a dozen times in a row, which
    // made the machine visibly stutter. Adding up the angle tick by tick leaves nothing to rescale.
    private void tickVisualAngle() {
        float target = getSpeed();
        // An engine that was already running when its chunk loaded must not appear to spin up again.
        if (!visualStarted || Math.abs(target - visualSpeed) < VISUAL_SNAP_RPM) visualSpeed = target;
        else visualSpeed += (target - visualSpeed) * VISUAL_EASING;
        visualStarted = true;

        // Wrapping moves both ends by the same amount, so the step between them stays intact.
        lastVisualAngle = visualAngle % 360;
        visualAngle = lastVisualAngle + convertToAngular(visualSpeed);
    }

    /** Rotation in radians for drawing, continuous across speed changes. */
    public float getVisualAngle(float partialTicks) {
        return Mth.lerp(partialTicks, lastVisualAngle, visualAngle) * Mth.DEG_TO_RAD;
    }

    public void update(BlockPos enginePos, float speed, float capacity) {
        BlockPos offset = worldPosition.subtract(enginePos);
        if (offset.equals(engineOffset) && generatedSpeed == speed && generatedCapacity == capacity) return;
        engineOffset = offset;
        generatedSpeed = speed;
        generatedCapacity = capacity;
        updateGeneratedRotation();
    }

    public void removePower(BlockPos enginePos) {
        if (!isPoweredBy(enginePos)) return;
        engineOffset = null;
        generatedSpeed = generatedCapacity = 0;
        updateGeneratedRotation();
    }

    /** Null until an engine has claimed this block. Synced, so the renderer can use it. */
    public net.minecraft.core.BlockPos getEnginePos() {
        return engineOffset == null ? null : worldPosition.subtract(engineOffset);
    }

    public boolean canBePoweredBy(BlockPos enginePos) { return engineOffset == null || isPoweredBy(enginePos); }
    private boolean isPoweredBy(BlockPos enginePos) { return worldPosition.subtract(enginePos).equals(engineOffset); }

    @Override
    public float getGeneratedSpeed() {
        return generatedSpeed;
    }

    @Override
    public float calculateAddedStressCapacity() {
        lastCapacityProvided = generatedCapacity;
        return generatedCapacity;
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (engineOffset != null) tag.putLong("EngineOffset", engineOffset.asLong());
        tag.putFloat("GeneratedSpeed", generatedSpeed);
        tag.putFloat("GeneratedCapacity", generatedCapacity);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        engineOffset = tag.contains("EngineOffset") ? BlockPos.of(tag.getLong("EngineOffset")) : null;
        generatedSpeed = tag.getFloat("GeneratedSpeed");
        generatedCapacity = tag.getFloat("GeneratedCapacity");
    }
}
