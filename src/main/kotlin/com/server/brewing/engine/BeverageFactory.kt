package com.server.brewing.engine

import com.server.brewing.config.BrewPayload
import com.server.brewing.config.MessageConfig
import com.server.brewing.config.PotionEffectSpec
import com.server.brewing.config.Recipe
import java.time.Instant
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
import org.bukkit.potion.PotionEffectType
import org.bukkit.potion.PotionType

/**
 * Builds finished drink items.
 *
 * Vanilla-first display: RGB color via [PotionMeta], optional glint via
 * `setEnchantmentGlintOverride`, and versioned payload on a single PDC key.
 */
class BeverageFactory(messages: MessageConfig) {

    private val payloadKey: NamespacedKey =
        requireNotNull(NamespacedKey.fromString(PAYLOAD_KEY)) { "invalid payload key: $PAYLOAD_KEY" }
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
        val item = ItemStack(Material.POTION)
        val meta = requireNotNull(item.itemMeta as? PotionMeta) {
            "a potion item must carry potion metadata"
        }
        meta.setBasePotionType(PotionType.WATER)
        meta.setColor(colorFor(recipe, effectiveTier))
        val name = messages.render(recipe.displayName)
        val displayName = if (effectiveTier == QualityTier.ARTISAN && highPrecision) {
            messages.get("item.precision-prefix").append(name)
        } else {
            name
        }
        meta.displayName(displayName)

        meta.lore(
            lore(
                recipe,
                effectiveTier,
                score,
                heat,
                brewer.name,
                effectiveTier == QualityTier.ARTISAN && highPrecision
            )
        )
        meta.setEnchantmentGlintOverride(effectiveTier == QualityTier.ARTISAN)
        applyVisualOverrides(meta, recipe)
        applyEffects(meta, recipe, effectiveTier, durationMultiplier)

        val ext = extensionEntries(batchIndex, highPrecision, durationMultiplier)

        meta.persistentDataContainer.set(
            payloadKey,
            PersistentDataType.STRING,
            payloadJson(recipe, tier, score, brewer, heat, ext)
        )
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

    /**
     * BURNT item for a ruined session before recipe locked, so no recipe
     * can be used as reference.
     */
    fun createRuined(brewer: Player, batchIndex: Int): ItemStack {
        val item = ItemStack(Material.POTION)
        val meta = requireNotNull(item.itemMeta as? PotionMeta) {
            "a potion item must carry potion metadata"
        }
        meta.setBasePotionType(PotionType.WATER)
        meta.setColor(BURNT_COLOR)
        meta.displayName(messages.get("item.ruined-name"))
        meta.lore(lore(null, QualityTier.BURNT, 0, null, brewer.name, false))
        meta.setEnchantmentGlintOverride(false)
        meta.addCustomEffect(
            PotionEffect(PotionEffectType.NAUSEA, NAUSEA_TICKS, 0, AMBIENT, PARTICLES, ICON),
            true
        )
        meta.persistentDataContainer.set(
            payloadKey,
            PersistentDataType.STRING,
            BrewPayload(
                BrewPayload.CURRENT_VERSION,
                "ruined",
                QualityTier.BURNT.name,
                0,
                brewer.uniqueId.toString(),
                brewer.name,
                Instant.now().epochSecond,
                "UNKNOWN",
                extensionEntries(batchIndex, false, 1.0)
            ).toJson()
        )
        item.itemMeta = meta
        return item
    }

    private fun payloadJson(
        recipe: Recipe,
        tier: QualityTier,
        score: Int,
        brewer: Player,
        heat: HeatSource,
        ext: Map<String, Any>
    ): String = BrewPayload(
        BrewPayload.CURRENT_VERSION,
        recipe.id,
        tier.name,
        score,
        brewer.uniqueId.toString(),
        brewer.name,
        Instant.now().epochSecond,
        heat.name,
        ext
    ).toJson()

    /** Liquid color per tier, separated so it can be tested without a server. */
    internal fun colorFor(recipe: Recipe, tier: QualityTier): Color = when (tier) {
        QualityTier.ARTISAN -> recipe.color
        QualityTier.WEAK -> blend(recipe.color, WEAK_MIX, 0.5)
        QualityTier.RAW -> blend(recipe.color, WEAK_MIX, 0.5)
        QualityTier.BURNT -> BURNT_COLOR
    }

    private fun blend(base: Color, target: Color, factor: Double): Color = Color.fromRGB(
        mix(base.red, target.red, factor),
        mix(base.green, target.green, factor),
        mix(base.blue, target.blue, factor)
    )

    private fun mix(from: Int, to: Int, factor: Double): Int =
        (from + (to - from) * factor).roundToInt()

    /**
     * Apply visual model override from recipe if specified. Both use non-deprecated APIs:
     * `setItemModel` and `setCustomModelDataComponent`.
     */
    private fun applyVisualOverrides(meta: PotionMeta, recipe: Recipe) {
        recipe.itemModel?.let { itemModel ->
            val model = NamespacedKey.fromString(itemModel)
            if (model != null) {
                meta.setItemModel(model)
            }
        }
        recipe.customModelData?.let { customModelData ->
            val component: CustomModelDataComponent = meta.customModelDataComponent
            component.floats = listOf(customModelData.toFloat())
            meta.setCustomModelDataComponent(component)
        }
    }

    /**
     * Apply potion effects according to tier. Tier `BURNT` uses nausea for 15 seconds.
     * Tier `WEAK` carries only the first recipe effect at half duration, while tier
     * `ARTISAN` carries every recipe effect at full or multiplied duration.
     */
    companion object {
        /** PDC key for the brewing payload. */
        const val PAYLOAD_KEY = "brewing:payload"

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
            recipe: Recipe,
            tier: QualityTier,
            durationMultiplier: Double
        ): List<EffectPlan> {
            if (tier == QualityTier.BURNT || tier == QualityTier.RAW) {
                return listOf(EffectPlan("NAUSEA", NAUSEA_TICKS, 0))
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
            ext["batch_index"] = batchIndex
            if (highPrecision) {
                ext["potency_bonus"] = durationMultiplier
            }
            return ext
        }

        @JvmStatic
        fun applyEffects(
            meta: PotionMeta,
            recipe: Recipe,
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
