package dev.timebreaker.content.rewind;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import dev.timebreaker.TBEntityTypes;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * A traveller's past self, left behind when they go back in time: a ghost that walks again where they walked over the
 * minutes they went back across, then fades, like the Flash's time remnants. It touches nothing and nothing touches it,
 * and it isn't saved: an echo lasts as long as the stretch it repeats.
 */
public class Echo extends LivingEntity {
	private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(Echo.class, EntityDataSerializers.OPTIONAL_UUID);

	// Server only: where the past self went, the game time it starts from and how long it lasts.
	@Nullable
	private TimeJournal.Track track;
	private long trackStart;
	private int length;

	public Echo(EntityType<? extends Echo> type, Level level) {
		super(type, level);
		noPhysics = true;
		setNoGravity(true);
		setInvulnerable(true);
		// Drawn as a ghost: invisible bodies that can still be seen render see-through.
		setInvisible(true);
	}

	/** Leaves the echo of a traveller who went back from to target, if they went anywhere meanwhile. */
	static void leave(ServerLevel level, TimeJournal journal, UUID traveller, long target, long from) {
		TimeJournal.Track track = journal.trackBetween(traveller, target, from);
		if (track == null || track.size() < 2)
			return;
		TimeJournal.Sample start = track.at(target);
		Echo echo = TBEntityTypes.ECHO.create(level);
		if (echo == null || start == null)
			return;
		echo.track = track;
		echo.trackStart = target;
		echo.length = (int) (from - target);
		echo.entityData.set(OWNER, Optional.of(traveller));
		echo.moveTo(start.x(), start.y(), start.z(), start.yRot(), start.xRot());
		ServerPlayer player = level.getServer().getPlayerList().getPlayer(traveller);
		if (player != null)
			echo.setCustomName(player.getName());
		level.addFreshEntity(echo);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(OWNER, Optional.empty());
	}

	/** The traveller this is the echo of. */
	@Nullable
	public UUID getOwner() {
		return entityData.get(OWNER).orElse(null);
	}

	@Override
	public void tick() {
		super.tick();
		if (level().isClientSide) {
			if (random.nextInt(3) == 0)
				level().addParticle(ParticleTypes.REVERSE_PORTAL, getRandomX(0.5), getRandomY(), getRandomZ(0.5), 0, 0.02, 0);
			return;
		}
		if (track == null || tickCount > length) {
			discard();
			return;
		}
		TimeJournal.Sample at = track.at(trackStart + tickCount);
		if (at == null)
			return;
		moveTo(at.x(), at.y(), at.z(), at.yRot(), at.xRot());
		setYHeadRot(at.yRot());
		yBodyRot = at.yRot();
	}

	@Override
	public void aiStep() {
		super.aiStep();
		// Moved by the server, like another player: the legs have to be worked out here.
		if (level().isClientSide)
			calculateEntityAnimation(false);
	}

	@Override
	public boolean isInvisibleTo(Player player) {
		return false;
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		return false;
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean canBeCollidedWith() {
		return false;
	}

	@Override
	public boolean isAffectedByPotions() {
		return false;
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public Iterable<ItemStack> getArmorSlots() {
		return List.of();
	}

	@Override
	public ItemStack getItemBySlot(EquipmentSlot slot) {
		return ItemStack.EMPTY;
	}

	@Override
	public void setItemSlot(EquipmentSlot slot, ItemStack stack) {}

	@Override
	public HumanoidArm getMainArm() {
		return HumanoidArm.RIGHT;
	}
}
