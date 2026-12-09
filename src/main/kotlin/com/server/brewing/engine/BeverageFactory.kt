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
     * @param recipe            locked recipe
     * @param tier              harvest quality tier
     * @param score             score 0-100 closeness-to-ideal
     * @param brewer            player harvesting
     * @param heat              heat source used
     * @param batchIndex        1-based index of this bottle within its batch
     * @param highPrecision     true when the brew reached the high precision threshold
     * @param durationMultiplier duration multiplier applied to every effect
     * @param spoiled           true when the batch is ruined or burnt through its window
     */
    fun create(
        recipe: Recipe,
        tier: QualityTier,
        score: Int,
        brewer: Player,
        heat: HeatSource,
        batchIndex: Int,
        highPrecision: Boolean,
        durationMultiplier: Double,
        spoiled: Boolean
    ): ItemStack {
        val effectiveTier = tierFor(spoiled, tier)
        val ext = extensionEntries(batchIndex, highPrecision, durationMultiplier)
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
        return createDrink(payload, effectiveTier, PortionState.UNDIVIDED, recipe, null)
    }

    /**
     * Builds the item of a drink that carries a portion state.
     *
     * The item is a potion that holds the payload of the brew, the portion
     * state of the drink, and the per-sip duration of every effect.
     *
     * @param payload payload of the brew the item carries
     * @param tier    tier shown on the item
     * @param portion portion state of the drink
     * @param recipe  recipe of the brew, or null when it is not known anymore
     * @param vessel  vessel that holds the drink, or null for a plain bottle
     */
    fun createDrink(
        payload: BrewPayload,
        tier: QualityTier?,
        portion: PortionState,
        recipe: Recipe?,
        vessel: VesselPreset?
    ): ItemStack {
        val item = ItemStack(Material.POTION)
        val meta = requireNotNull(item.itemMeta as? PotionMeta) {
            "a potion item must carry potion metadata"
        }
        meta.setBasePotionType(PotionType.WATER)
        if (payload.recipeId != null && tier != null) {
            meta.setColor(colorFor(recipe, tier))
        }
        meta.displayName(displayNameOf(payload, tier, recipe, vessel))
        meta.lore(loreOf(payload, tier, recipe, portion))
        meta.setEnchantmentGlintOverride(tier == QualityTier.ARTISAN)
        applyVisualOverrides(meta, recipe, vessel)
        applyPortionEffects(meta, payload, tier, portion, recipe)
        meta.persistentDataContainer.set(
            payloadKey,
            PersistentDataType.STRING,
            payloadWithPortion(payload, portion).toJson()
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
     * The empty vessel carries the same payload key as a drink, so there is
     * exactly one place where the state of a drink lives. It never carries a
     * tier, so it never carries the nausea of a burnt brew.
     */
    fun createVessel(preset: VesselPreset): ItemStack {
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
                BrewPayload.EXT_SIPS_TOTAL to 0
            )
        )
        return createDrink(payload, null, PortionState(preset.id, 0, 0, emptyMap()), null, preset)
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
     * @param item            item that carries the payload
     * @param knownVesselIds  ids of the vessels the server has loaded
     */
    fun portionOf(item: ItemStack, knownVesselIds: Set<String>): PortionState? {
        val payload = payloadOf(item) ?: return null
        val state = PortionState.resolve(payload, knownVesselIds)
        if (state.baseDurationTicks.isNotEmpty()) {
            return state
        }
        val meta = item.itemMeta as? PotionMeta ?: return state
        val durations = LinkedHashMap<String, Int>()
        for (effect in meta.customEffects) {
            durations[effect.type.key.key.uppercase(Locale.ROOT)] = effect.duration
        }
        val uniform = payload.baseDurationNumber()
        val base = if (uniform != null && durations.isNotEmpty()) {
            durations.keys.associateWith { uniform }
        } else {
            durations
        }
        return state.copy(baseDurationTicks = base)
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
     */
    internal fun lore(
        recipe: Recipe?,
        tier: QualityTier,
        score: Int,
        heat: HeatSource?,
        brewer: String,
        highPrecision: Boolean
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
     * The name of a drink: the vessel that holds it, the recipe it was brewed
     * from, or the id of the recipe as a last resort.
     */
    private fun displayNameOf(
        payload: BrewPayload,
        tier: QualityTier?,
        recipe: Recipe?,
        vessel: VesselPreset?
    ): Component {
        val source = vessel?.displayName ?: recipe?.displayName ?: payload.recipeId ?: return Component.empty()
        val name = messages.render(source)
        return if (tier == QualityTier.ARTISAN && payload.potencyBonus() != null) {
            messages.get("item.precision-prefix").append(name)
        } else {
            name
        }
    }

    /**
     * The lore of a drink, with the pip line of a divided drink at the end.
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
            payload.potencyBonus() != null
        ).toMutableList()
        if (portion.divided) {
            lines.add(messages.render("<gray>${SensoryCues.pips(portion.sipsLeft, portion.sipsTotal)}"))
        }
        return lines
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
     * A divided drink carries the per-sip duration of every effect, an
     * undivided drink carries the duration of the recipe.
     */
    private fun applyPortionEffects(
        meta: PotionMeta,
        payload: BrewPayload,
        tier: QualityTier?,
        portion: PortionState,
        recipe: Recipe?
    ) {
        if (tier == null) {
            // An empty vessel carries no brew, so it carries no effect either.
            meta.clearCustomEffects()
            return
        }
        if (!portion.divided) {
            applyEffects(meta, recipe, tier, payload.potencyBonus() ?: 1.0)
            return
        }
        meta.clearCustomEffects()
        for ((type, baseTicks) in portion.baseDurationTicks) {
            val effectType = PotionEffectSpec.resolveType(type) ?: continue
            val amplifier = recipe?.effects
                ?.firstOrNull { it.type.equals(type, ignoreCase = true) }
                ?.amplifier ?: 0
            meta.addCustomEffect(
                PotionEffect(
                    effectType,
                    SipEngine.perSipTicks(baseTicks, portion.sipsTotal),
                    amplifier,
                    AMBIENT,
                    PARTICLES,
                    ICON
                ),
                true
            )
        }
    }

    /**
     * The payload of a drink with the portion state written into it.
     *
     * The other extension entries, the batch index and the potency bonus, stay
     * untouched.
     */
    private fun payloadWithPortion(payload: BrewPayload, portion: PortionState): BrewPayload {
        val ext = LinkedHashMap<String, Any>(payload.ext.orEmpty())
        if (portion.vesselId != null) {
            ext[BrewPayload.EXT_VESSEL_ID] = portion.vesselId
        } else {
            ext.remove(BrewPayload.EXT_VESSEL_ID)
        }
        if (portion.divided || portion.vesselId != null) {
            ext.putAll(portionEntries(portion))
        } else {
            ext.remove(BrewPayload.EXT_SIPS_LEFT)
            ext.remove(BrewPayload.EXT_SIPS_TOTAL)
            ext.remove(BrewPayload.EXT_BASE_DURATION_TICKS)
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
         */
        @JvmStatic
        fun extensionEntries(
            batchIndex: Int,
            highPrecision: Boolean,
            durationMultiplier: Double
        ): Map<String, Any> {
            val ext = mutableMapOf<String, Any>()
            ext[BrewPayload.EXT_BATCH_INDEX] = batchIndex
            if (highPrecision) {
                ext[BrewPayload.EXT_POTENCY_BONUS] = durationMultiplier
            }
            return ext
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

        @JvmStatic
        fun applyEffects(
            meta: PotionMeta,
            recipe: Recipe?,
            tier: QualityTier,
            durationMultiplier: Double
        ) {
            for (plan in effectPlan(recipe, tier, durationMultiplier)) {
                val type = PotionEffectSpec.resolveType(plan.type) ?: continue
                meta.addCustomEffect(
                    PotionEffect(
                        type,
                        maxOf(1, plan.durationTicks),
                        plan.amplifier,
                        AMBIENT,
                        PARTICLES,
                        ICON
                    ),
                    true
                )
            }
        }
    }
}
