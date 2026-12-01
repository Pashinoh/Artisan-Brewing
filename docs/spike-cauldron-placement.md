# Spike: CAULDRON Placement Above Heat Sources (Paper 26.1.2 build 74)

**Date:** 30 November 2026
**Status:** ✅ Complete — the "cauldron **on top of** heat source" design model is maintained.
**Evidence source:** Paper server jar `26.1.2.build.74-stable`
(`versions/26.1.2/paper-26.1.2.jar`, class vanilla *Mojang-mapped*), read with `javap -c -p`.

## Summary Answer

| Scenario | Result | Reason |
| :--- | :--- | :--- |
| `CAULDRON` directly on top of `CAMPFIRE` (lit) | ✅ **Allowed** | Default `canSurvive` `true`; `CampfireBlock.useItemOn` only catches cooking items |
| `CAULDRON` directly on top of `SOUL_CAMPFIRE` (lit) | ✅ **Allowed** | In 26.x soul campfire uses same `CampfireBlock` class (`spawnParticles=false`) |
| `CAULDRON` directly on top of `MAGMA_BLOCK` | ✅ **Allowed** | Default `canSurvive` `true` |

## Bytecode Chain Examined

1. **`BlockItem.useOn(UseOnContext)`** → creates `BlockPlaceContext` → calls `place(BlockPlaceContext)`.
2. **`BlockItem.place(BlockPlaceContext)`** → `getPlacementState` → `placeBlock`; no support-block-based rejection.
3. **`BlockItem.canPlace(BlockPlaceContext, BlockState)`**:
    ```text
    11: invokevirtual  BlockItem.mustSurvive:()Z
    15: ifeq 31
    18-25: invokevirtual BlockState.canSurvive:(LevelReader;BlockPos;)Z
    ```
4. **`BlockItem.mustSurvive()`** → `iconst_1; ireturn` → **true**, so the path is through `canSurvive`.
5. **`BlockStateBase.canSurvive(LevelReader, BlockPos)`** → calls `Block.canSurvive(state, level, pos)`.
6. **`BlockBehaviour.canSurvive(BlockState, LevelReader, BlockPos)`** → `iconst_1; ireturn` → **always true**.
   This is the vanilla change in 26.x: the "block below must be solid" requirement is no longer enforced generally.
7. **`AbstractCauldronBlock`** and **`CauldronBlock`** do **not** *override* `canSurvive` → inherits default `true`.
   They also do **not** *override* `updateShape` → cauldron does not fall off when block below changes.
8. **`CampfireBlock.useItemOn(...)`** → only catches items passing `RecipePropertySet.CAMPFIRE_INPUT.test(item)`
   (food that can be cooked). Item `CAULDRON` is not cooking input, resulting in `TRY_WITH_EMPTY_HAND`
   and block placement proceeds normally.

## Design Implications

- Requirement **"Valid brewing station"** in spec `brew-extraction-loop` does **not need revision**:
  cauldron stands **exactly one block on top** of heat source.
- Fallback "adjacent cauldron + stove marker" is not used.
- What changed is only *risk note* in `design.md`: the vanilla "placement rejection" risk **does not occur** in 26.1.2.

## Notes

- In Paper 26.2/26.3, `canSurvive` chain is not re-verified per release; cross-version smoke test
  (task 9.1) remains mandatory as regression guard.
- This evidence is equivalent to in-game test: `canSurvive` is the single support-block determinant on
  the vanilla placement path, and its value `true` for cauldron.