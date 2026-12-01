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

    private val payloadKey: NamespacedKey = NamespacedKey.fromString(PAYLOAD_KEY)!!
    private val messages: MessageConfig = messages

    /**
     * Creates a drink item for a harvest result.
     *
     * @param recipe      locked recipe
     * @param tier        harvest quality tier
     * @param score       score 0-100 closeness-to-ideal
     * @param brewer      player harvesting
     * @param heat        heat source used
     */
    fun create(
        recipe: Recipe,
        tier: QualityTier,
        score: Int,
        brewer: Player,
        heat: HeatSource
    ): ItemStack {
        val item = ItemStack(Material.POTION)
        val meta = item.itemMeta as PotionMeta
        meta.setBasePotionType(PotionType.WATER)
        meta.setColor(colorFor(recipe, tier))
        meta.displayName(messages.render(recipe.displayName))

        val lore = mutableListOf<Component>()
        for (line in recipe.lore) {
            lore.add(messages.render(line))
        }
        lore.add(messages.get("lore.tier", Placeholder.unparsed("tier", tier.name)))
        lore.add(messages.get("lore.score", Placeholder.unparsed("score", score.toString())))
        if (tier == QualityTier.ARTISAN) {
            lore.add(messages.get("lore.brewer", Placeholder.unparsed("brewer", brewer.name)))
        }
        lore.add(messages.get("lore.heat", Placeholder.unparsed("heat", heat.name)))
        meta.lore(lore)
        meta.setEnchantmentGlintOverride(tier == QualityTier.ARTISAN)
        applyVisualOverrides(meta, recipe)
        applyEffects(meta, recipe, tier)

        meta.persistentDataContainer.set(
            payloadKey,
            PersistentDataType.STRING,
            payloadJson(recipe, tier, score, brewer, heat)
        )
        item.itemMeta = meta
        return item
    }

    /**
     * BURNT item for a ruined session before recipe locked, so no recipe
     * can be used as reference.
     */
    fun createRuined(brewer: Player): ItemStack {
        val item = ItemStack(Material.POTION)
        val meta = item.itemMeta as PotionMeta
        meta.setBasePotionType(PotionType.WATER)
        meta.setColor(BURNT_COLOR)
        meta.displayName(messages.get("beverage.ruined-name"))
        meta.lore(
            listOf(
                messages.get("lore.tier", Placeholder.unparsed("tier", QualityTier.BURNT.name)),
                messages.get("lore.score", Placeholder.unparsed("score", "0")),
                messages.get("lore.brewer", Placeholder.unparsed("brewer", brewer.name))
            )
        )
        meta.setEnchantmentGlintOverride(false)
        meta.addCustomEffect(PotionEffect(PotionEffectType.NAUSEA, 60, 0, true, false, false), true)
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
                emptyMap()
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
        heat: HeatSource
    ): String = BrewPayload(
        BrewPayload.CURRENT_VERSION,
        recipe.id,
        tier.name,
        score,
        brewer.uniqueId.toString(),
        brewer.name,
        Instant.now().epochSecond,
        heat.name,
        emptyMap()
    ).toJson()

    /** Liquid color per tier, separated so it can be tested without a server. */
    internal fun colorFor(recipe: Recipe, tier: QualityTier): Color = when (tier) {
        QualityTier.ARTISAN -> recipe.color
        QualityTier.WEAK -> blend(recipe.color, WEAK_MIX, 0.5)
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
     * Apply potion effects according to tier. Tier `BURNT` uses nausea for 3 seconds.
     */
    companion object {
        /** PDC key for the brewing payload. */
        const val PAYLOAD_KEY = "brewing:payload"

        private val BURNT_COLOR = Color.fromRGB(74, 59, 44)
        private val WEAK_MIX = Color.fromRGB(255, 255, 255)

        @JvmStatic
        fun applyEffects(meta: PotionMeta, recipe: Recipe, tier: QualityTier) {
            if (tier == QualityTier.BURNT) {
                meta.addCustomEffect(PotionEffect(PotionEffectType.NAUSEA, 60, 0, true, false, false), true)
                return
            }
            val factor = if (tier == QualityTier.WEAK) 0.5 else 1.0
            for (spec in recipe.effects) {
                val type = PotionEffectSpec.resolveType(spec.type) ?: continue
                val duration = (spec.durationSeconds * 20 * factor).roundToInt()
                meta.addCustomEffect(
                    PotionEffect(type, maxOf(1, duration), spec.amplifier, true, false, false),
                    true
                )
            }
        }
    }
}
