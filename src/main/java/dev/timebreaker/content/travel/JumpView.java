package dev.timebreaker.content.travel;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * A jump through a core's wormhole ({@link TimeMachine}) seen from inside the sphere it sends back. The core's
 * renderer reports the jump it draws; outside the sphere it lenses the sphere instead, and this does nothing.
 * <ul>
 *   <li>Departing: the field's well deepens and clocks inside slow down against the world outside, so the sky races
 *       ahead faster and faster, and light from outside arrives blueshifted.</li>
 *   <li>Rewinding: a flash, then the sky winds back to where it was while the field steps back through its past.</li>
 * </ul>
 * Only the sky's clock on this client is touched: the server's time goes on as normal and takes over again after.
 */
public final class JumpView {
	/** Extra ticks of day time per tick at the very end of the departure. */
	private static final double MAX_SKY_SPEED = 400;
	/** A report older than this, in ticks, means the jump ended or went out of sight. */
	private static final int STALE_TICKS = 5;

	private record Report(Vec3 center, float radius, TimeMachine.Phase phase, float progress, long gameTime) {}

	@Nullable
	private static Report report;
	private static double skyOffset;
	private static double rewindFrom;
	private static double appliedOffset;
	private static long lastShown = Long.MIN_VALUE;

	private JumpView() {}

	/** Called by the core's renderer every frame while a jump is under way. */
	public static void report(TemporalChamberBlockEntity core, float partialTicks) {
		TimeMachine machine = core.getTimeMachine();
		report = new Report(Vec3.atCenterOf(core.getBlockPos()), machine.getRadius(), machine.getPhase(),
			machine.progress(core.getLevel(), partialTicks), core.getLevel().getGameTime());
	}

	/** Whether the camera is inside a sphere being sent back. */
	public static boolean inside(Vec3 center, float radius) {
		return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(center) < radius * radius;
	}

	@Nullable
	private static Report current(ClientLevel level) {
		if (report == null || level.getGameTime() - report.gameTime() > STALE_TICKS)
			return null;
		return inside(report.center(), report.radius()) ? report : null;
	}

	public static void onClientTick(ClientTickEvent.Post event) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			report = null;
			skyOffset = rewindFrom = appliedOffset = 0;
			return;
		}
		Report jump = current(level);
		if (jump == null)
			skyOffset = 0;
		else if (jump.phase() == TimeMachine.Phase.DEPARTING) {
			skyOffset += MAX_SKY_SPEED * jump.progress() * jump.progress();
			rewindFrom = skyOffset;
		} else if (jump.phase() == TimeMachine.Phase.REWINDING)
			skyOffset = rewindFrom * (1 - jump.progress());
		else
			skyOffset = 0;
		applySky(level);
	}

	/**
	 * Shows the sky skyOffset ticks ahead of the real time of day. The client moves its clock on by itself each tick and
	 * the server corrects it now and then, so a time near what was last set is still offset, and anything else is the
	 * server's.
	 */
	private static void applySky(ClientLevel level) {
		if (skyOffset == 0 && appliedOffset == 0)
			return;
		long shown = level.getDayTime();
		long real = Math.abs(shown - lastShown) <= 2 ? shown - Math.round(appliedOffset) : shown;
		long next = real + Math.round(skyOffset);
		level.setDayTime(next);
		lastShown = next;
		appliedOffset = skyOffset;
	}

	public static void renderOverlay(GuiGraphics graphics, DeltaTracker deltaTracker) {
		ClientLevel level = Minecraft.getInstance().level;
		Report jump = level == null ? null : current(level);
		if (jump == null)
			return;
		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		float progress = jump.progress();
		if (jump.phase() == TimeMachine.Phase.DEPARTING) {
			// Gravitational blueshift of the light falling in from outside.
			graphics.fill(0, 0, width, height, alpha(0.35f * progress * progress) | 0x2050FF);
		} else if (jump.phase() == TimeMachine.Phase.REWINDING) {
			if (progress < 0.15f)
				graphics.fill(0, 0, width, height, alpha(1 - progress / 0.15f) | 0xFFFFFF);
			graphics.fill(0, 0, width, height, alpha(0.25f * (1 - progress)) | 0x8040C0);
		}
	}

	private static int alpha(float alpha) {
		return Math.round(Math.max(0, Math.min(1, alpha)) * 255) << 24;
	}
}
