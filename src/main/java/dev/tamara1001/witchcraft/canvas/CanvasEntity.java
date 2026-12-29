package dev.tamara1001.witchcraft.canvas;

import dev.tamara1001.witchcraft.ModContent;
import dev.tamara1001.witchcraft.net.OpenDrawPayload;
import dev.tamara1001.witchcraft.seal.SealService;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Rotations;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A sheet of paper in the world. Left floating or resting on something, it keeps its drawing. While a player holds it
 * up to draw it is only the image of the sheet in their hand: every change goes to that item, and it is never saved.
 */
public class CanvasEntity extends Entity {
	/** How the ink glows. */
	public static final int DARK = 0, PREPARED = 1, ACTIVE = 2;

	public static final EntityDataSerializer<Ink> INK_SERIALIZER = EntityDataSerializer.forValueType(Ink.STREAM_CODEC.cast());
	private static final EntityDataAccessor<Integer> STYLE = SynchedEntityData.defineId(CanvasEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Rotations> POSE = SynchedEntityData.defineId(CanvasEntity.class, EntityDataSerializers.ROTATIONS);
	private static final EntityDataAccessor<Boolean> FLIPPED = SynchedEntityData.defineId(CanvasEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Ink> INK = SynchedEntityData.defineId(CanvasEntity.class, INK_SERIALIZER);
	private static final EntityDataAccessor<Integer> PAGE = SynchedEntityData.defineId(CanvasEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> GLOW = SynchedEntityData.defineId(CanvasEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<String> SIGIL = SynchedEntityData.defineId(CanvasEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<String> GUIDE = SynchedEntityData.defineId(CanvasEntity.class, EntityDataSerializers.STRING);

	/** Entity id of the player holding it up, or -1. */
	private static final EntityDataAccessor<Integer> HOLDER = SynchedEntityData.defineId(CanvasEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> FLOATING = SynchedEntityData.defineId(CanvasEntity.class, EntityDataSerializers.BOOLEAN);

	private ServerPlayer holder;
	private ItemStack sheet = ItemStack.EMPTY;
	private Vec3 lastEye;
	private int putAway = -1;
	private CanvasInk pages = CanvasInk.BLANK;
	private int glowTicks;
	/** Belongs to the place: nobody can take it, and a reset leaves it blank with this guide. Null if it is somebody's. */
	private String fixedGuide;
	/** Client only: age at which the glow last changed, to animate it from there. */
	public int glowSince;
	/** Client only: age at which it was last flipped. */
	public int flippedSince = -1000;

	public CanvasEntity(EntityType<? extends CanvasEntity> type, Level level) {
		super(type, level);
		setNoGravity(true);
		noPhysics = true;
	}

	public static CanvasEntity create(ServerLevel level, CanvasStyle style, Vec3 center, float pitch, float yaw, float roll, boolean flipped) {
		var canvas = new CanvasEntity(ModContent.CANVAS, level);
		canvas.entityData.set(STYLE, style.ordinal());
		canvas.pose(center, pitch, yaw, roll, flipped);
		return canvas;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		data.define(STYLE, CanvasStyle.SHEET.ordinal());
		data.define(POSE, new Rotations(0, 0, 0));
		data.define(FLIPPED, false);
		data.define(INK, Ink.EMPTY);
		data.define(PAGE, 0);
		data.define(GLOW, DARK);
		data.define(SIGIL, "");
		data.define(GUIDE, "");
		data.define(HOLDER, -1);
		data.define(FLOATING, false);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);
		if (STYLE.equals(key) || POSE.equals(key)) setBoundingBox(makeBoundingBox());
		if (GLOW.equals(key)) glowSince = tickCount;
		if (FLIPPED.equals(key) && tickCount > 2) flippedSince = tickCount;
	}

	public CanvasStyle style() { return CanvasStyle.byOrdinal(entityData.get(STYLE)); }
	public Ink ink() { return entityData.get(INK); }
	public int page() { return entityData.get(PAGE); }
	public int glow() { return entityData.get(GLOW); }
	/** Id of the sigil that was read last, which picks the colour of the glow. */
	public String sigil() { return entityData.get(SIGIL); }
	/** Spell of the grimoire shown as a faint guide to trace, or empty. */
	public String guide() { return entityData.get(GUIDE); }
	public void setGuide(String spell) {
		entityData.set(GUIDE, spell);
		writeToSheet();
	}
	public boolean held() { return entityData.get(HOLDER) >= 0; }
	public boolean heldBy(Player player) { return entityData.get(HOLDER) == player.getId(); }
	public boolean fixed() { return fixedGuide != null; }

	/** Makes it part of the place, with a guide to trace. */
	public CanvasEntity fix(String guide, boolean floating) {
		fixedGuide = guide;
		entityData.set(FLOATING, floating);
		setGuide(guide);
		return this;
	}

	/** After a reset the fixed ones are blank again, and those left around by the players are gone. */
	public void reset() {
		if (held()) return;
		if (!fixed()) {
			discard();
			return;
		}
		setPages(CanvasInk.BLANK);
		setGuide(fixedGuide);
		setGlow(DARK, "", 0);
	}

	public boolean floating() { return entityData.get(FLOATING); }
	public Rotations rotations() { return entityData.get(POSE); }
	public boolean flipped() { return entityData.get(FLIPPED); }
	public CanvasInk pages() { return pages; }

	public CanvasFrame frame() {
		Rotations r = rotations();
		return CanvasFrame.of(position(), r.x(), r.y(), r.z(), flipped());
	}

	public void pose(Vec3 center, float pitch, float yaw, float roll, boolean flipped) {
		setPos(center);
		setYRot(Mth.wrapDegrees(yaw));
		setXRot(pitch);
		entityData.set(POSE, new Rotations(pitch, Mth.wrapDegrees(yaw), Mth.wrapDegrees(roll)));
		entityData.set(FLIPPED, flipped);
	}

	public void setPages(CanvasInk value) {
		pages = value;
		entityData.set(PAGE, value.page());
		entityData.set(INK, value.current());
		writeToSheet();
	}

	/** New drawing for the open page. On the client it is only a preview until the server answers. */
	public void setInk(Ink ink) {
		pages = pages.withCurrent(ink);
		entityData.set(INK, ink);
		writeToSheet();
	}

	// ---------------------------------------------------------------- in a player's hand

	void hold(ServerPlayer player, ItemStack stack) {
		holder = player;
		sheet = stack;
		lastEye = player.getEyePosition();
		entityData.set(HOLDER, player.getId());
	}

	/** Lets go of it: from now on it stays in the air, and the hand has one sheet less. */
	public void leaveFloating() {
		if (holder == null) return;
		sheet.consume(1, holder);
		holder = null;
		sheet = ItemStack.EMPTY;
		putAway = -1;
		entityData.set(HOLDER, -1);
		entityData.set(FLOATING, true);
		playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f, 1.2f);
	}

	/** Goes back to the hand in some ticks, or a bit after its spell starts. */
	public void putAwayIn(int ticks) { if (holder != null) putAway = ticks; }

	/** Keeps the item up to date. Only one sheet of a pile gets the ink, the rest goes to the inventory. */
	private void writeToSheet() {
		if (holder == null || sheet.isEmpty()) return;
		if (pages.equals(sheet.getOrDefault(ModContent.CANVAS_INK, CanvasInk.BLANK)) && guide().equals(sheet.getOrDefault(ModContent.GUIDE, ""))) return;
		ItemStack rest = sheet.getCount() > 1 ? sheet.split(sheet.getCount() - 1) : ItemStack.EMPTY;
		if (pages.isBlank()) sheet.remove(ModContent.CANVAS_INK);
		else sheet.set(ModContent.CANVAS_INK, pages);
		if (guide().isEmpty()) sheet.remove(ModContent.GUIDE);
		else sheet.set(ModContent.GUIDE, guide());
		if (!rest.isEmpty() && !holder.getInventory().add(rest)) holder.drop(rest, false);
	}

	private void tickHeld() {
		boolean inHand = holder.getMainHandItem() == sheet || holder.getOffhandItem() == sheet;
		if (!holder.isAlive() || holder.isRemoved() || holder.level() != level() || !inHand || putAway == 0) {
			discard();
			return;
		}
		if (putAway > 0) putAway--;
		Vec3 eye = holder.getEyePosition();
		if (!eye.equals(lastEye)) setPos(position().add(eye.subtract(lastEye)));
		lastEye = eye;
	}

	public void turnPage(int by) { openPage(Math.floorMod(pages.page() + by, style().pages)); }

	public void openPage(int page) {
		if (page < 0 || page >= style().pages || page == pages.page()) return;
		setPages(pages.turn(page));
		setGlow(DARK, "", 0);
		playSound(SoundEvents.BOOK_PAGE_TURN, 0.8f, 0.95f + random.nextFloat() * 0.1f);
	}

	/** Lights the ink. An active seal goes dark by itself after {@code ticks}. */
	public void setGlow(int glow, String sigil, int ticks) {
		entityData.set(SIGIL, sigil);
		entityData.set(GLOW, glow);
		glowTicks = ticks;
		if (glow == ACTIVE && putAway >= 0) putAway = Math.min(ticks, 24);
	}

	@Override
	public void tick() {
		super.tick();
		if (level().isClientSide()) {
			if (floating() && random.nextInt(30) == 0) {
				CanvasFrame f = frame();
				Vec3 p = position().add(f.right().scale((random.nextDouble() - 0.5) * style().width)).add(f.up().scale(-style().height / 2));
				level().addParticle(ParticleTypes.END_ROD, p.x, p.y, p.z, 0, -0.01, 0);
			}
			return;
		}
		if (glow() == ACTIVE && --glowTicks <= 0) entityData.set(GLOW, DARK);
		if (holder != null) tickHeld();
	}

	@Override
	protected AABB makeBoundingBox(Vec3 at) {
		if (entityData == null) return super.makeBoundingBox(at);
		CanvasStyle style = style();
		Rotations r = rotations();
		CanvasFrame f = CanvasFrame.of(at, r.x(), r.y(), r.z(), false);
		double w = style.width / 2, h = style.height / 2, d = 0.03;
		double x = Math.abs(f.right().x) * w + Math.abs(f.up().x) * h + d;
		double y = Math.abs(f.right().y) * w + Math.abs(f.up().y) * h + d;
		double z = Math.abs(f.right().z) * w + Math.abs(f.up().z) * h + d;
		return new AABB(at.x - x, at.y - y, at.z - z, at.x + x, at.y + y, at.z + z);
	}

	@Override public boolean isPickable() { return !isRemoved() && !held(); }
	@Override public boolean shouldBeSaved() { return !held() && super.shouldBeSaved(); }
	@Override public boolean isPushable() { return false; }

	/** Use to draw on it, sneak and use to take it. */
	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		if (player instanceof ServerPlayer server) {
			if (player.isSecondaryUseActive() && !fixed()) take(player);
			else if (PenItem.ready(server)) ServerPlayNetworking.send(server, new OpenDrawPayload(getId()));
		}
		return InteractionResult.SUCCESS;
	}

	private void take(Player player) {
		ItemStack stack = asItem();
		discard();
		if (!player.getInventory().add(stack)) player.drop(stack, false);
		playSound(SoundEvents.ITEM_FRAME_REMOVE_ITEM, 1f, 1f);
	}

	/** Takes the drawings and the guide a sheet had in the inventory. The opposite of {@link #asItem}. */
	public void readItem(ItemStack stack) {
		setPages(stack.getOrDefault(ModContent.CANVAS_INK, CanvasInk.BLANK));
		setGuide(stack.getOrDefault(ModContent.GUIDE, ""));
	}

	public ItemStack asItem() {
		var stack = new ItemStack(ModContent.CANVAS_ITEMS.get(style()));
		if (!pages.isBlank()) stack.set(ModContent.CANVAS_INK, pages);
		return stack;
	}

	@Override public ItemStack getPickResult() { return asItem(); }

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (isRemoved() || held() || fixed() || !(source.getEntity() instanceof Player player)) return false;
		take(player);
		return true;
	}

	/** Reads the drawing again and casts it if the ring is closed. */
	public void readSeal(ServerPlayer author) { SealService.read(this, author); }

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		// Until 0.2.0 it was a number that also counted a smaller sheet, which is gone.
		entityData.set(STYLE, in.getString("canvas").map(id -> CanvasStyle.byId(id).ordinal()).orElseGet(() -> Math.max(0, in.getIntOr("style", 1) - 1)));
		in.read("rotation", Rotations.CODEC).ifPresent(r -> entityData.set(POSE, r));
		entityData.set(FLIPPED, in.getBooleanOr("flipped", false));
		setPages(in.read("ink", CanvasInk.CODEC).orElse(CanvasInk.BLANK));
		setGuide(in.getStringOr("guide", ""));
		entityData.set(FLOATING, in.getBooleanOr("floating", false));
		fixedGuide = in.getString("fixed_guide").orElse(null);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		out.putString("canvas", style().id);
		out.store("rotation", Rotations.CODEC, rotations());
		out.putBoolean("flipped", flipped());
		out.store("ink", CanvasInk.CODEC, pages);
		out.putString("guide", guide());
		out.putBoolean("floating", floating());
		if (fixed()) out.putString("fixed_guide", fixedGuide);
	}

}
