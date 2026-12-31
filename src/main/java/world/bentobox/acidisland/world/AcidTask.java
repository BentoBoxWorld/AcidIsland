package world.bentobox.acidisland.world;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World.Environment;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.MagmaCube;
import org.bukkit.entity.Monster;
import org.bukkit.entity.WaterMob;
import org.bukkit.scheduler.BukkitTask;

import com.google.common.base.Enums;

import world.bentobox.acidisland.AcidIsland;
import world.bentobox.acidisland.events.EntityDamageByAcidEvent;
import world.bentobox.acidisland.events.EntityDamageByAcidEvent.Acid;
import world.bentobox.acidisland.events.ItemDestroyByAcidEvent;
import world.bentobox.acidisland.geysers.GeyserOfferingsTask;
import world.bentobox.acidisland.listeners.AcidEffect;

public class AcidTask {
    private final AcidIsland addon;
    private static final List<EntityType> IMMUNE;
    static {
        List<EntityType> i = new ArrayList<>();
        i.add(EntityType.POLAR_BEAR);
        i.add(EntityType.TURTLE);
        i.add(EntityType.DROWNED);
        i.add(EntityType.GUARDIAN);
        i.add(EntityType.ELDER_GUARDIAN);
        Enums.getIfPresent(EntityType.class, "AXOLOTL").toJavaUtil().ifPresent(i::add);
        IMMUNE = Collections.unmodifiableList(i);
    }
    private Map<Entity, Long> itemsInWater = new ConcurrentHashMap<>();
    private final BukkitTask findMobsTask;

    /**
     * Runs repeating tasks to deliver acid damage to mobs, etc.
     * @param addon - addon
     */
    public AcidTask(AcidIsland addon) {
        this.addon = addon;
        findMobsTask = Bukkit.getScheduler().runTaskTimer(addon.getPlugin(), this::findEntities, 0L, 20L);
    }

    void findEntities() {
        Map<Entity, Long> burnList = new WeakHashMap<>();
        for (Entity e : getEntityStream()) {
            if (isAcidSusceptible(e)) {
                int x = e.getLocation().getBlockX() >> 4;
                int z = e.getLocation().getBlockZ() >> 4;
                if (e.getWorld().isChunkLoaded(x, z)
                        && e.getLocation().getBlock().getType().equals(Material.WATER)) {
                    addToBurnList(e, burnList);
                }
            }
        }
        // Remove any entities not on the burn list
        itemsInWater.keySet().removeIf(i -> !burnList.containsKey(i));
        if (!burnList.isEmpty()) {
            // Burn everything
            Bukkit.getScheduler().runTask(addon.getPlugin(), () -> burnList.forEach(this::applyDamage));
        }
    }

    private boolean isAcidSusceptible(Entity e) {
        return e instanceof Item || (!IMMUNE.contains(e.getType()) && !(e instanceof WaterMob));
    }

    private void addToBurnList(Entity e, Map<Entity, Long> burnList) {
        Environment environment = e.getWorld().getEnvironment();
        int monsterDamage = addon.getSettings().getAcidDamageMonster(environment);
        int animalDamage = addon.getSettings().getAcidDamageAnimal(environment);
        if ((e instanceof Monster || e instanceof MagmaCube) && monsterDamage > 0) {
            burnList.put(e, (long) monsterDamage);
        } else if (e instanceof Animals && animalDamage > 0
                && (!e.getType().equals(EntityType.CHICKEN) || addon.getSettings().isAcidDamageChickens())) {
            burnList.put(e, (long) animalDamage);
        } else if (addon.getSettings().getAcidDestroyItemTime() > 0 && e instanceof Item) {
            burnList.put(e, System.currentTimeMillis());
        }
    }

    void applyDamage(Entity e, long damage) {
        if (e instanceof LivingEntity livingEntity) {
            double actualDamage = Math.max(0, damage - damage * AcidEffect.getDamageReduced(livingEntity));
            EntityDamageByAcidEvent event = new EntityDamageByAcidEvent(e, actualDamage, Acid.WATER);
            // Fire event
            Bukkit.getPluginManager().callEvent(event);
            if (!event.isCancelled()) {
                livingEntity.damage(actualDamage);
            }
        } else if (addon.getSettings().getAcidDestroyItemTime() > 0 && e instanceof Item item) {
            // Item
            if (e.getLocation().getBlock().getType().equals(Material.WATER)) {
                itemsInWater.putIfAbsent(e, damage + addon.getSettings().getAcidDestroyItemTime() * 1000);
                if (System.currentTimeMillis() > itemsInWater.get(e)) {
                    itemsInWater.remove(e);
                    // Items dissolving within a vent's pool are counted as
                    // offerings rather than lost to the acid
                    GeyserOfferingsTask geysers = addon.getGeyserOfferingsTask();
                    if (geysers != null && geysers.offerToVent(item)) {
                        return;
                    }
                    e.getWorld().playSound(e.getLocation(), Sound.ENTITY_CREEPER_PRIMED, 3F, 3F);
                    e.remove();
                    // Fire event
                    Bukkit.getPluginManager().callEvent(new ItemDestroyByAcidEvent(item));
                }
            } else {
                itemsInWater.remove(e);
            }
        }
    }

    /**
     * @return a stream of all entities in this world and the nether and end if those are island worlds too.
     */
    List<Entity> getEntityStream() {
        List<Entity> entityStream = new ArrayList<>(addon.getOverWorld().getEntities());
        // Nether and end
        if (addon.getSettings().isNetherGenerate() && addon.getSettings().isNetherIslands()) {
            entityStream.addAll(Objects.requireNonNull(addon.getNetherWorld()).getEntities());
        }
        if (addon.getSettings().isEndGenerate() && addon.getSettings().isEndIslands()) {
            entityStream.addAll(Objects.requireNonNull(addon.getEndWorld()).getEntities());
        }
        return entityStream;
    }

    /**
     * Cancel tasks running
     */
    public void cancelTasks() {
        if (findMobsTask != null) findMobsTask.cancel();
    }

    /**
     * @return the itemsInWater
     */
    Map<Entity, Long> getItemsInWater() {
        return itemsInWater;
    }

    /**
     * @param itemsInWater the itemsInWater to set
     */
    void setItemsInWater(Map<Entity, Long> itemsInWater) {
        this.itemsInWater = itemsInWater;
    }
}
