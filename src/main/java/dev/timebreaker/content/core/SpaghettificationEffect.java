package dev.timebreaker.content.core;

import java.util.Set;

import dev.timebreaker.TBDamageTypes;
import dev.timebreaker.TBEffects;
import dev.timebreaker.TimeBreaker;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.EffectCure;

/**
 * A player past the point of no return. For {@link #DURATION} ticks they can't move and watch the fall (drawn by
 * {@link PlungeView} on their side); then the tides, which stretch along the fall and squeeze across it, pull them
 * apart. Nothing cures it.
 */
public class SpaghettificationEffect extends MobEffect {
	public static final int DURATION = 100;

	public SpaghettificationEffect() {
		super(MobEffectCategory.HARMFUL, 0x1A0B2E);
		addAttributeModifier(Attributes.MOVEMENT_SPEED, TimeBreaker.asResource("spaghettification_speed"), -1,
			AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		addAttributeModifier(Attributes.JUMP_STRENGTH, TimeBreaker.asResource("spaghettification_jump"), -1,
			AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		addAttributeModifier(Attributes.GRAVITY, TimeBreaker.asResource("spaghettification_gravity"), -1,
			AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	public static void begin(Player player) {
		if (player.hasEffect(TBEffects.SPAGHETTIFICATION))
			return;
		player.addEffect(new MobEffectInstance(TBEffects.SPAGHETTIFICATION, DURATION, 0, false, false, false));
		player.level().playSound(null, player.blockPosition(), SoundEvents.PORTAL_TRIGGER, SoundSource.PLAYERS, 1, 0.5f);
	}

	@Override
	public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
		return true;
	}

	@Override
	public boolean applyEffectTick(LivingEntity entity, int amplifier) {
		entity.setDeltaMovement(Vec3.ZERO);
		if (entity.level().isClientSide)
			return true;
		if (entity instanceof Player player && (player.isCreative() || player.isSpectator()))
			return false;
		MobEffectInstance instance = entity.getEffect(TBEffects.SPAGHETTIFICATION);
		if (instance != null && instance.endsWithin(1))
			entity.hurt(TBDamageTypes.spaghettification(entity.level()), Float.MAX_VALUE);
		return true;
	}

	@Override
	public void fillEffectCures(Set<EffectCure> cures, MobEffectInstance effectInstance) {}
}
