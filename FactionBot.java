package com.example.factions;

import java.util.EnumSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

public class FactionBot extends PathfinderMob {
    public enum Role {
        KING("Король"), MERCHANT("Торговец"), WORKER("Рабочий"),
        BUILDER("Строитель"), SOLDIER("Солдат");
        final String title;
        Role(String title) { this.title = title; }
        boolean fights() { return this == SOLDIER || this == KING; }
    }

    private static final EntityDataAccessor<Boolean> RAIDER =
            SynchedEntityData.defineId(FactionBot.class, EntityDataSerializers.BOOLEAN);
    private Role role = Role.WORKER;
    /** Указ короля: тревога. */
    private boolean alarm;

    public FactionBot(EntityType<? extends FactionBot> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20)
                .add(Attributes.MOVEMENT_SPEED, 0.5)
                .add(Attributes.ATTACK_DAMAGE, 2)
                .add(Attributes.FOLLOW_RANGE, 32);
    }

    public boolean isRaider() { return entityData.get(RAIDER); }

    public void setup(boolean raider, Role newRole) {
        entityData.set(RAIDER, raider);
        role = newRole;
        setCustomName(Component.literal((raider ? "§c" : "§a") + newRole.title));
        setPersistenceRequired();
        ItemStack tool = switch (newRole) {
            case SOLDIER -> new ItemStack(raider ? Items.IRON_AXE : Items.IRON_SWORD);
            case KING -> new ItemStack(Items.GOLDEN_SWORD);
            case WORKER -> new ItemStack(Items.IRON_PICKAXE);
            case BUILDER -> new ItemStack(Items.BRICKS);
            case MERCHANT -> new ItemStack(Items.EMERALD);
        };
        setItemSlot(EquipmentSlot.MAINHAND, tool);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(RAIDER, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 0.7, true) {
            @Override public boolean canUse() { return role.fights() && super.canUse(); }
        });
        goalSelector.addGoal(2, new FollowKingGoal());
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.5));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, LivingEntity.class,
                10, true, false, this::isEnemy));
    }

    /** Разбойники нападают первыми, жители только на разбойников. */
    private boolean isEnemy(LivingEntity other) {
        if (!role.fights()) return false;
        if (other instanceof FactionBot bot) return bot.isRaider() != isRaider();
        return isRaider() && other instanceof Player;
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        if (target instanceof FactionBot bot && bot.isRaider() == isRaider()) return false;
        return super.canAttack(target);
    }

    /** Раз в 5 секунд король раздаёт указы своим подданным. */
    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (role != Role.KING || tickCount % 100 != 0) return;
        var around = level().getEntitiesOfClass(FactionBot.class, getBoundingBox().inflate(48));
        boolean danger = around.stream().anyMatch(b -> b.isRaider() != isRaider());
        around.stream().filter(b -> b.isRaider() == isRaider()).forEach(b -> b.alarm = danger);
    }

    /** Солдаты держатся рядом с королём, остальные бегут к нему при тревоге. */
    private class FollowKingGoal extends Goal {
        private FactionBot king;

        FollowKingGoal() { setFlags(EnumSet.of(Flag.MOVE)); }

        @Override
        public boolean canUse() {
            if (role == Role.KING || getTarget() != null) return false;
            if (role != Role.SOLDIER && !alarm) return false;
            king = level().getEntitiesOfClass(FactionBot.class, getBoundingBox().inflate(48),
                    b -> b.role == Role.KING && b.isRaider() == isRaider())
                    .stream().findFirst().orElse(null);
            return king != null && distanceToSqr(king) > 25;
        }

        @Override
        public void start() { getNavigation().moveTo(king, 0.6); }

        @Override
        public boolean canContinueToUse() {
            return !getNavigation().isDone() && getTarget() == null;
        }
    }

    /** Торговля: ПКМ изумрудом по торговцу. */
    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (role != Role.MERCHANT || !held.is(Items.EMERALD) || getTarget() != null) {
            return super.mobInteract(player, hand);
        }
        if (!level().isClientSide) {
            held.consume(1, player);
            player.getInventory().placeItemBackInInventory(
                    new ItemStack(Items.BREAD, isRaider() ? 2 : 6));
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public boolean removeWhenFarAway(double distance) { return false; }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Raider", isRaider());
        tag.putString("Role", role.name());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(RAIDER, tag.getBoolean("Raider"));
        if (tag.contains("Role")) role = Role.valueOf(tag.getString("Role"));
    }
}
