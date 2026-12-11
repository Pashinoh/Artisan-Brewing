package com.server.brewing.engine

import com.server.brewing.config.BrewPayload
import com.server.brewing.config.MessageConfig
import com.server.brewing.config.PortionState
import com.server.brewing.config.PotionEffectSpec
import com.server.brewing.config.Recipe
import com.server.brewing.config.VesselPreset
import io.papermc.paper.datacomponent.DataComponentTypes
import java.time.Instant
import java.util.Locale
import kotlin.math.roundToInt
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.PotionMeta
import org.bukkit.inventory.meta.components.CustomModelDataComponent
import org.bukkit.persistence.PersistentDataType
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionType

/**
 * Builds finished drink items.
 *
 * Vanilla-first display: RGB color via [PotionMeta], optional glint via
 * `setEnchantmentGlintOverride`, and versioned payload on a single PDC key.
 */
class BeverageFactory(messages: MessageConfig) {

    private val payloadKey: NamespacedKey =
        requireNotNull(NamespacedKey.fromString(BrewPayload.PAYLOAD_KEY)) {
            "invalid payload key: ${BrewPayload.PAYLOAD_KEY}"
        }
    private val messages: MessageConfig = messages

    /**
     * Creates a drink item for a harvest result.
     *
     * The duration of an artisan brew follows its score, so the effects of a
     * brew that just missed the ideal time are shorter than the effects of a
     * perfect one. The high precision mark is a separate thing: it names the
     * brews that reach the threshold, and it never changes a duration.
     *
     * @param recipe                      locked recipe
     * @param tier                        harvest quality tier
     * @param score                       score 0-100 of the tier band
     * @param brewer                      player harvesting
     * @param heat                        heat source used
     * @param batchIndex                  1-based index of this bottle within its batch
     * @param highPrecision               true when the brew reached the high precision threshold
     * @param highPrecisionDurationMultiplier duration multiplier of a perfect artisan brew
     * @param spoiled                     true when the batch is ruined or burnt through its window
     * @param sample                      environment sampled at the lock
     */
    fun create(
        recipe: Recipe,
        tier: QualityTier,
        score: Int,
        brewer: Player,
        heat: HeatSource,
        batchIndex: Int,
        highPrecision: Boolean,
        highPrecisionDurationMultiplier: Double,
        spoiled: Boolean,
        sample: TerroirSample = TerroirSample.EMPTY
    ): ItemStack {
        val effectiveTier = tierFor(spoiled, tier)
        val multiplier = durationMultiplier(
            effectiveTier,
            score,
            highPrecisionDurationMultiplier,
            sample
        )
        val precise = highPrecision && effectiveTier == QualityTier.ARTISAN
        val ext = extensionEntries(batchIndex, precise, highPrecisionDurationMultiplier, sample)
        val payload = BrewPayload(
            BrewPayload.CURRENT_VERSION,
            recipe.id,
            tier.name,
            score,
            brewer.uniqueId.toString(),
            brewer.name,
            Instant.now().epochSecond,
            heat.name,
            ext
        )
        return createDrink(payload, effectiveTier, PortionState.UNDIVIDED, recipe, null, multiplier)
    }

    /**
     * Builds the item of a drink that carries a portion state.
     *
     * The item is a potion that holds the payload of the brew, the portion
     * state of the drink, and the undivided dose of every effect.
     *
     * @param payload payload of the brew the item carries
     * @param tier    tier shown on the item
     * @param portion portion state of the drink
     * @param recipe  recipe of the brew, or null when it is not known anymore
     * @param vessel  vessel that holds the drink, or null for a plain bottle
     * @param durationMultiplier duration of the effects when the drink carries
     *                            no stored dose, or null to use the potency
     *                            bonus of the payload
     */
    fun createDrink(
        payload: BrewPayload,
        tier: QualityTier?,
        portion: PortionState,
        recipe: Recipe?,
        vessel: VesselPreset?,
        durationMultiplier: Double? = null
    ): ItemStack {
        // The slots of a vessel are its capacity, so the pip count can never
        // grow beyond it.
        val state = if (vessel == null) {
            portion
        } else {
            val slots = portion.sipsTotal.coerceAtMost(vessel.maxSips)
            portion.copy(
                sipsTotal = slots,
                sipsLeft = portion.sipsLeft.coerceIn(0, slots)
            )
        }
        // The item is always built from scratch, so a rebuild never carries a
        // visual or an effect of the item it replaces.
        val item = ItemStack(Material.POTION)
        val meta = requireNotNull(item.itemMeta as? PotionMeta) {
            "a potion item must carry potion metadata"
        }
        meta.setBasePotionType(PotionType.WATER)
        if (payload.recipeId != null && tier != null) {
            meta.setColor(colorFor(recipe, tier))
        }
        meta.displayName(displayNameOf(payload, tier, recipe, vessel))
        meta.lore(loreOf(payload, tier, recipe, state))
        meta.setEnchantmentGlintOverride(tier == QualityTier.ARTISAN)
        applyVisualOverrides(meta, recipe, vessel)
        applyEffectsOfDrink(meta, tier, state, recipe, durationMultiplier ?: (payload.potencyBonus() ?: 1.0))
        // The payload records the durations the item really carries, so a later
        // rebuild keeps them even when the recipe is gone.
        val stored = payloadWithPortion(payload, state.copy(baseDurationTicks = durationsOf(meta)))
        meta.persistentDataContainer.set(
            payloadKey,
            PersistentDataType.STRING,
            stored.toJson()
        )
        item.itemMeta = meta
        if (vessel != null) {
            // Vessels of different sip states must never end up in one stack.
            item.setData(DataComponentTypes.MAX_STACK_SIZE, 1)
        }
        return item
    }

    /**
     * Builds the empty vessel of a preset.
     *
     * The empty vessel is a plain glass bottle that carries the payload of the
     * vessel it is: the id of the preset, no brew, and the capacity of the
     * preset as its number of pip slots. It never carries a tier, so it never
     * carries the nausea of a burnt brew.
     */
    fun createEmptyVessel(preset: VesselPreset): ItemStack {
        val item = ItemStack(Material.GLASS_BOTTLE)
        val meta = requireNotNull(item.itemMeta) {
            "a glass bottle must carry item metadata"
        }
        meta.displayName(messages.render(preset.displayName))
        meta.lore(
            listOf(
                messages.get(
                    "item.lore.empty",
                    Placeholder.unparsed("capacity", preset.maxSips.toString())
                ),
                messages.render("<gray>${SensoryCues.pips(0, preset.maxSips)}")
            )
        )
        val payload = BrewPayload(
            BrewPayload.CURRENT_VERSION,
            null,
            null,
            0,
            null,
            null,
            0L,
            null,
            mapOf(
                BrewPayload.EXT_VESSEL_ID to preset.id,
                BrewPayload.EXT_SIPS_LEFT to 0,
                BrewPayload.EXT_SIPS_TOTAL to preset.maxSips
            )
        )
        meta.persistentDataContainer.set(
            payloadKey,
            PersistentDataType.STRING,
            payload.toJson()
        )
        item.itemMeta = meta
        // Vessels of different sip states must never end up in one stack.
        item.setData(DataComponentTypes.MAX_STACK_SIZE, 1)
        return item
    }

    /**
     * Builds a vessel that holds clean water.
     *
     * The water is a plain potion of the vanilla water type: it carries no
     * effect and no brew, so a player can drink it without a sip of a brew.
     * The pips show how much water is left.
     *
     * @param preset    vessel that holds the water
     * @param sipsLeft  pips of water that are present
     * @param rainwater true when the water is rain water
     */
    fun createWaterVessel(
        preset: VesselPreset,
        sipsLeft: Int,
        rainwater: Boolean = false
    ): ItemStack {
        val left = sipsLeft.coerceIn(0, preset.maxSips)
        val item = ItemStack(Material.POTION)
        val meta = requireNotNull(item.itemMeta as? PotionMeta) {
            "a potion item must carry potion metadata"
        }
        meta.setBasePotionType(PotionType.WATER)
        meta.clearCustomEffects()
        meta.displayName(
            messages.render(preset.displayName)
                .append(Component.text(" • "))
                .append(messages.get("item.water-name"))
        )
        meta.lore(listOf(messages.render("<gray>${SensoryCues.pips(left, preset.maxSips)}")))
        val ext = LinkedHashMap<String, Any>()
        ext[BrewPayload.EXT_VESSEL_ID] = preset.id
        ext[BrewPayload.EXT_SIPS_LEFT] = left
        ext[BrewPayload.EXT_SIPS_TOTAL] = preset.maxSips
        ext[BrewPayload.EXT_IS_WATER] = true
        if (rainwater) {
            ext[BrewPayload.EXT_WATER_ORIGIN] = BrewPayload.WATER_ORIGIN_RAINWATER
        }
        val payload = BrewPayload(
            BrewPayload.CURRENT_VERSION,
            null,
            null,
            0,
            null,
            null,
            0L,
            null,
            ext
        )
        meta.persistentDataContainer.set(
            payloadKey,
            PersistentDataType.STRING,
            payload.toJson()
        )
        item.itemMeta = meta
        // Vessels of different sip states must never end up in one stack.
        item.setData(DataComponentTypes.MAX_STACK_SIZE, 1)
        return item
    }

    /**
     * Builds a plain bottle of clean water.
     *
     * The bottle carries no payload: it is a vanilla water bottle, so it can
     * be used at a cauldron and drunk like any other. A bottle of rain water
     * carries the origin of its water, so the provenance survives the decant.
     *
     * @param rainwater true when the water is rain water
     */
    fun createWaterBottle(rainwater: Boolean = false): ItemStack {
        val item = ItemStack(Material.POTION)
        val meta = requireNotNull(item.itemMeta as? PotionMeta) {
            "a potion item must carry potion metadata"
        }
        meta.setBasePotionType(PotionType.WATER)
        if (rainwater) {
            val payload = BrewPayload(
                BrewPayload.CURRENT_VERSION,
                null,
                null,
                0,
                null,
                null,
                0L,
                null,
                mapOf(
                    BrewPayload.EXT_IS_WATER to true,
                    BrewPayload.EXT_WATER_ORIGIN to BrewPayload.WATER_ORIGIN_RAINWATER
                )
            )
            meta.persistentDataContainer.set(
                payloadKey,
                PersistentDataType.STRING,
                payload.toJson()
            )
        }
        item.itemMeta = meta
        return item
    }

    /**
     * The payload of an item, or null when the item carries none.
     */
    fun payloadOf(item: ItemStack): BrewPayload? {
        if (item.type == Material.AIR) {
            return null
        }
        val meta = item.itemMeta ?: return null
        val json = meta.persistentDataContainer.get(payloadKey, PersistentDataType.STRING)
        return BrewPayload.parse(json)
    }

    /**
     * The portion state of an item, or null when the item carries no payload.
     *
     * @param item       item that carries the payload
     * @param capacities capacity of every loaded vessel, by id
     */
    fun portionOf(item: ItemStack, capacities: Map<String, Int>): PortionState? {
        val payload = payloadOf(item) ?: return null
        val state = PortionState.resolve(payload, capacities)
        if (state.baseDurationTicks.isNotEmpty()) {
            return state
        }
        val meta = item.itemMeta as? PotionMeta ?: return state
        return state.copy(baseDurationTicks = durationsOf(meta))
    }

    /**
     * BURNT item for a ruined session before recipe locked, so no recipe
     * can be used as reference.
     */
    fun createRuined(brewer: Player, batchIndex: Int): ItemStack {
        val payload = BrewPayload(
            BrewPayload.CURRENT_VERSION,
            "ruined",
            QualityTier.BURNT.name,
            0,
            brewer.uniqueId.toString(),
            brewer.name,
            Instant.now().epochSecond,
            "UNKNOWN",
            extensionEntries(batchIndex, false, 1.0)
        )
        val item = createDrink(payload, QualityTier.BURNT, PortionState.UNDIVIDED, null, null)
        val meta = requireNotNull(item.itemMeta as? PotionMeta)
        meta.displayName(messages.get("item.ruined-name"))
        item.itemMeta = meta
        return item
    }

    /**
     * Lore lines of a finished drink.
     *
     * The flavor text stays italic and gray, the data lines are plain, and the
     * quality line carries the score and the precision bonus.
     *
     * @param recipe locked recipe, null for a batch that never locked one
     * @param heat   heat source, null when the batch had none
     * @param traits names of the traits that were sampled at the lock
     */
    internal fun lore(
        recipe: Recipe?,
        tier: QualityTier,
        score: Int,
        heat: HeatSource?,
        brewer: String,
        highPrecision: Boolean,
        traits: List<String> = emptyList()
    ): List<Component> {
        val lines = mutableListOf<Component>()
        if (recipe != null) {
            for (line in recipe.lore) {
                lines.add(messages.render("<gray><italic>$line</italic>"))
            }
            lines.add(Component.empty())
        }
        val quality = messages.get(
            "item.lore.quality",
            Placeholder.unparsed("tier", tier.displayName),
            Placeholder.unparsed("score", score.toString())
        )
        lines.add(
            if (highPrecision) {
                quality.append(messages.get("item.lore.precision"))
            } else {
                quality
            }
        )
        if (heat != null) {
            lines.add(messages.get("item.lore.heat", Placeholder.unparsed("heat", heat.displayName)))
        }
        if (traits.isNotEmpty()) {
            lines.add(
                messages.get(
                    "item.lore.terroir",
                    Placeholder.unparsed("traits", traits.joinToString(", "))
                )
            )
        }
        lines.add(messages.get("item.lore.brewer", Placeholder.unparsed("brewer", brewer)))
        return lines
    }

    /** Liquid color per tier, separated so it can be tested without a server. */
    internal fun colorFor(recipe: Recipe?, tier: QualityTier): Color = when (tier) {
        QualityTier.ARTISAN -> recipe?.color ?: SensoryCues.WHITE
        QualityTier.WEAK -> recipe?.let { blend(it.color, WEAK_MIX, 0.5) } ?: SensoryCues.WHITE
        QualityTier.RAW -> recipe?.let { blend(it.color, WEAK_MIX, 0.5) } ?: SensoryCues.WHITE
        QualityTier.BURNT -> BURNT_COLOR
    }

    /**
     * The name of a drink: the vessel that holds it and the recipe it was
     * brewed from, or the id of the recipe as a last resort.
     */
    private fun displayNameOf(
        payload: BrewPayload,
        tier: QualityTier?,
        recipe: Recipe?,
        vessel: VesselPreset?
    ): Component {
        val brew = recipe?.displayName?.let { messages.render(it) }
            ?: payload.recipeId?.let { Component.text(it) }
            ?: return Component.empty()
        val base = if (vessel != null) {
            messages.render(vessel.displayName).append(Component.text(" • ")).append(brew)
        } else {
            brew
        }
        return if (tier == QualityTier.ARTISAN && payload.potencyBonus() != null) {
            messages.get("item.precision-prefix").append(base)
        } else {
            base
        }
    }

    /**
     * The lore of a drink, with the pip line of the drink at the end.
     *
     * The pip line is always there: one pip per slot, a filled pip for every
     * dose that is present and an empty pip for every slot that is free.
     */
    private fun loreOf(
        payload: BrewPayload,
        tier: QualityTier?,
        recipe: Recipe?,
        portion: PortionState
    ): List<Component> {
        if (tier == null || payload.recipeId == null) {
            return emptyList()
        }
        val lines = lore(
            recipe,
            tier,
            payload.score,
            heatSourceOf(payload),
            payload.brewerName ?: "",
            payload.potencyBonus() != null,
            traitNamesOf(payload)
        ).toMutableList()
        lines.add(messages.render("<gray>${SensoryCues.pips(portion.sipsLeft, portion.sipsTotal)}"))
        return lines
    }

    /**
     * The names of the traits the payload carries, in readable words.
     */
    private fun traitNamesOf(payload: BrewPayload): List<String> {
        val traits = payload.environment()?.get("traits") as? List<*> ?: return emptyList()
        return traits.mapNotNull { entry ->
            val name = entry as? String ?: return@mapNotNull null
            TerroirTrait.byName(name)?.displayName ?: name
        }
    }

    /**
     * The heat source of a payload, or null when it is not one of the known
     * sources.
     */
    private fun heatSourceOf(payload: BrewPayload): HeatSource? =
        HeatSource.entries.firstOrNull { it.name == payload.heatSource }

    /**
     * Apply visual model override from the vessel, or from the recipe when the
     * drink is not in a vessel. Both use non-deprecated APIs:
     * `setItemModel` and `setCustomModelDataComponent`.
     */
    private fun applyVisualOverrides(meta: PotionMeta, recipe: Recipe?, vessel: VesselPreset?) {
        val itemModel = vessel?.itemModel ?: recipe?.itemModel
        val customModelData = vessel?.customModelData ?: recipe?.customModelData
        itemModel?.let { model ->
            val key = NamespacedKey.fromString(model)
            if (key != null) {
                meta.setItemModel(key)
            }
        }
        customModelData?.let { data ->
            val component: CustomModelDataComponent = meta.customModelDataComponent
            component.floats = listOf(data.toFloat())
            meta.setCustomModelDataComponent(component)
        }
    }

    /**
     * Apply the effects of a drink.
     *
     * The recipe decides which effects the drink carries, and the stored dose
     * decides how long they last: a drink that carries a dose keeps that dose,
     * so a vessel never hands out a stronger sip than the brew it holds. The
     * effects are always built from the recipe of the brew, so a rebuilt drink
     * never carries an effect of the brew it replaces. When the recipe is gone,
     * the stored duration keeps the drink usable.
     */
    private fun applyEffectsOfDrink(
        meta: PotionMeta,
        tier: QualityTier?,
        portion: PortionState,
        recipe: Recipe?,
        durationMultiplier: Double
    ) {
        meta.clearCustomEffects()
        if (tier == null) {
            // An empty vessel carries no brew, so it carries no effect either.
            return
        }
        if (recipe == null) {
            for ((type, baseTicks) in portion.baseDurationTicks) {
                val effectType = PotionEffectSpec.resolveType(type) ?: continue
                meta.addCustomEffect(
                    PotionEffect(
                        effectType,
                        maxOf(1, SipEngine.doseTicks(baseTicks)),
                        0,
                        AMBIENT,
                        PARTICLES,
                        ICON
                    ),
                    true
                )
            }
            return
        }
        val stored = portion.baseDurationTicks
        for (plan in effectPlan(recipe, tier, durationMultiplier)) {
            val effectType = PotionEffectSpec.resolveType(plan.type) ?: continue
            val key = effectType.key.key.uppercase(Locale.ROOT)
            val ticks = stored[key] ?: plan.durationTicks
            meta.addCustomEffect(
                PotionEffect(
                    effectType,
                    maxOf(1, ticks),
                    plan.amplifier,
                    AMBIENT,
                    PARTICLES,
                    ICON
                ),
                true
            )
        }
    }

    /**
     * The durations of the effects an item carries, per effect type.
     */
    private fun durationsOf(meta: PotionMeta): Map<String, Int> {
        val durations = LinkedHashMap<String, Int>()
        for (effect in meta.customEffects) {
            durations[effect.type.key.key.uppercase(Locale.ROOT)] = effect.duration
        }
        return durations
    }

    /**
     * The payload of a drink with the portion state written into it.
     *
     * The sip entries are always written, so every brew knows how many doses
     * it holds. The batch index and the potency bonus stay untouched.
     */
    private fun payloadWithPortion(payload: BrewPayload, portion: PortionState): BrewPayload {
        val ext = LinkedHashMap<String, Any>(payload.ext.orEmpty())
        if (portion.vesselId != null) {
            ext[BrewPayload.EXT_VESSEL_ID] = portion.vesselId
        } else {
            ext.remove(BrewPayload.EXT_VESSEL_ID)
        }
        ext.putAll(portionEntries(portion))
        if (!portion.isWater) {
            ext.remove(BrewPayload.EXT_IS_WATER)
        }
        return payload.copy(ext = ext)
    }

    private fun blend(base: Color, target: Color, factor: Double): Color = Color.fromRGB(
        mix(base.red, target.red, factor),
        mix(base.green, target.green, factor),
        mix(base.blue, target.blue, factor)
    )

    private fun mix(from: Int, to: Int, factor: Double): Int =
        (from + (to - from) * factor).roundToInt()

    /**
     * Apply potion effects according to tier. Tier `BURNT` uses nausea for 15 seconds.
     * Tier `WEAK` carries only the first recipe effect at half duration, while tier
     * `ARTISAN` carries every recipe effect at full or multiplied duration.
     */
    companion object {
        private val BURNT_COLOR = Color.fromRGB(74, 59, 44)
        private val WEAK_MIX = Color.fromRGB(255, 255, 255)

        /** Ticks of nausea a burnt or ruined brew carries. */
        private const val NAUSEA_TICKS = 300

        /** The shortest duration multiplier an artisan brew can carry. */
        private const val ARTISAN_MIN_MULTIPLIER = 0.90

        /** The longest duration multiplier a brew can carry. */
        private const val MAX_MULTIPLIER = 1.40

        /**
         * Visibility flags of every effect on a brewed beverage.
         *
         * The three argument constructor of Paper 26.1 assumes an ambient
         * effect, which draws the beacon style border in the inventory. The
         * explicit flags keep the potion border, show the icon in the status
         * area, and let the swirl particles blend with other effects.
         */
        private const val AMBIENT = false
        private const val PARTICLES = true
        private const val ICON = true

        /**
         * Tier of a harvested bottle.
         *
         * A spoiled batch always yields the burnt potion, no matter which tier the
         * extraction curve would have reported.
         */
        @JvmStatic
        fun tierFor(spoiled: Boolean, tier: QualityTier): QualityTier =
            if (spoiled) QualityTier.BURNT else tier

        /**
         * The duration multiplier of a tier.
         *
         * An artisan brew scales with its score, the other tiers keep their
         * own duration. The potency bonus of the sampled environment is added
         * to an artisan brew, and the result never passes the cap.
         *
         * @param score               score of the brew
         * @param highPrecisionMultiplier duration multiplier of a perfect artisan brew
         * @param sample              environment sampled at the lock
         */
        @JvmStatic
        @JvmOverloads
        fun durationMultiplier(
            tier: QualityTier,
            score: Int,
            highPrecisionMultiplier: Double,
            sample: TerroirSample = TerroirSample.EMPTY
        ): Double {
            val base = if (tier == QualityTier.ARTISAN) {
                artisanMultiplier(score, highPrecisionMultiplier)
            } else {
                1.0
            }
            return (base + sample.potencyBonusFor(tier)).coerceIn(ARTISAN_MIN_MULTIPLIER, MAX_MULTIPLIER)
        }

        /**
         * The duration multiplier of an artisan brew.
         *
         * The scale runs from 0.90 at a score of 70 to the high precision
         * multiplier at a score of 100, without a gap in between: every artisan
         * brew lasts longer than the recipe asks for, and only a perfect one
         * reaches the high precision multiplier.
         */
        @JvmStatic
        fun artisanMultiplier(score: Int, highPrecisionMultiplier: Double): Double {
            val top = highPrecisionMultiplier.coerceAtLeast(ARTISAN_MIN_MULTIPLIER)
            val ratio = ((score - 70.0) / 30.0).coerceIn(0.0, 1.0)
            return (ARTISAN_MIN_MULTIPLIER + (top - ARTISAN_MIN_MULTIPLIER) * ratio)
                .coerceIn(ARTISAN_MIN_MULTIPLIER, top)
        }

        /**
         * One effect that a tier applies, with its duration already scaled to ticks.
         */
        data class EffectPlan(val type: String, val durationTicks: Int, val amplifier: Int)

        /**
         * Effects a tier applies, with the duration of each already scaled.
         *
         * `WEAK` carries only the first recipe effect at half duration, `ARTISAN`
         * carries every recipe effect at the given multiplier, and `BURNT` and `RAW`
         * carry nausea only.
         */
        @JvmStatic
        fun effectPlan(
            recipe: Recipe?,
            tier: QualityTier,
            durationMultiplier: Double
        ): List<EffectPlan> {
            if (tier == QualityTier.BURNT || tier == QualityTier.RAW) {
                return listOf(EffectPlan("NAUSEA", NAUSEA_TICKS, 0))
            }
            if (recipe == null) {
                return emptyList()
            }
            val factor = when (tier) {
                QualityTier.WEAK -> 0.5
                QualityTier.ARTISAN -> durationMultiplier
                QualityTier.RAW, QualityTier.BURNT -> 1.0
            }
            val specs = if (tier == QualityTier.WEAK) recipe.effects.take(1) else recipe.effects
            return specs.map { spec ->
                EffectPlan(
                    spec.type,
                    maxOf(1, (spec.durationSeconds * 20 * factor).roundToInt()),
                    spec.amplifier
                )
            }
        }

        /**
         * Extension entries recorded on the payload of a harvested bottle.
         *
         * The environment of the brew is written as one entry, so the traits
         * and the modifiers they produced travel with the bottle.
         *
         * @param batchIndex   1-based index of the bottle
         * @param highPrecision true when the brew reached the high precision mark
         * @param durationMultiplier duration multiplier of a perfect artisan brew
         * @param sample       environment sampled at the lock
         */
        @JvmStatic
        @JvmOverloads
        fun extensionEntries(
            batchIndex: Int,
            highPrecision: Boolean,
            durationMultiplier: Double,
            sample: TerroirSample = TerroirSample.EMPTY
        ): Map<String, Any> {
            val ext = mutableMapOf<String, Any>()
            ext[BrewPayload.EXT_BATCH_INDEX] = batchIndex
            if (highPrecision) {
                ext[BrewPayload.EXT_POTENCY_BONUS] = durationMultiplier
            }
            if (sample.traits.isNotEmpty()) {
                ext[BrewPayload.EXT_ENV] = environmentEntries(sample)
            }
            return ext
        }

        /**
         * The environment of a brew: the traits that were sampled and the
         * modifiers they produced.
         */
        @JvmStatic
        fun environmentEntries(sample: TerroirSample): Map<String, Any> {
            val env = LinkedHashMap<String, Any>()
            env["traits"] = sample.names()
            env["speed_multiplier"] = sample.speedMultiplier
            env["window_multiplier"] = sample.windowMultiplier
            env["score_bonus"] = sample.scoreBonus
            env["potency_bonus"] = sample.potencyBonus
            return env
        }

        /**
         * Extension entries that record the portion state of a drink.
         *
         * The undivided duration is a number when every effect of the drink
         * lasts the same and a map from effect type to duration when they
         * differ.
         */
        @JvmStatic
        fun portionEntries(portion: PortionState): Map<String, Any> {
            val ext = mutableMapOf<String, Any>()
            portion.vesselId?.let { ext[BrewPayload.EXT_VESSEL_ID] = it }
            ext[BrewPayload.EXT_SIPS_LEFT] = portion.sipsLeft
            ext[BrewPayload.EXT_SIPS_TOTAL] = portion.sipsTotal
            if (portion.isWater) {
                ext[BrewPayload.EXT_IS_WATER] = true
            }
            if (portion.baseDurationTicks.isNotEmpty()) {
                ext[BrewPayload.EXT_BASE_DURATION_TICKS] = baseDurationValue(portion.baseDurationTicks)
            }
            return ext
        }

        /**
         * The undivided duration of the effects: one number when every effect
         * lasts the same, a map from effect type to duration when they differ.
         */
        @JvmStatic
        fun baseDurationValue(base: Map<String, Int>): Any {
            val distinct = base.values.distinct()
            return if (distinct.size == 1) distinct.first() else base
        }
    }
}
