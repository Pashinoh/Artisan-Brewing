package com.server.brewing.config

/**
 * One vessel preset loaded from `vessels.yml`.
 *
 * @param id             id of the preset, used for the recipe key and the payload
 * @param displayName    name shown on the vessel item
 * @param maxSips        sips the vessel holds at most
 * @param sipsPerBottle  sips the vessel takes from one poured bottle
 * @param ingredients    materials and prerequisite vessels that craft an empty vessel
 * @param itemModel      model of the vessel, or null for the vanilla appearance
 * @param customModelData custom model data of the vessel, or null
 */
data class VesselPreset(
    val id: String,
    val displayName: String,
    val maxSips: Int,
    val sipsPerBottle: Int,
    val ingredients: List<VesselIngredient>,
    val itemModel: String?,
    val customModelData: Int?
)
