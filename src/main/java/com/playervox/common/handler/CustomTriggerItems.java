package com.playervox.common.handler;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 自定义触发快捷键的「触发条件」判定：主手或副手任一物品 id 等于条件 id 即通过。
 *
 * 客户端按键前判一次（不满足时静默无反应），服务端收包后再用玩家真实主副手判一次（防作弊）。
 * 客户端与服务端共用同一套规则，避免两边判定不一致。
 */
public final class CustomTriggerItems {

    private CustomTriggerItems() {}

    /**
     * 玩家主手或副手是否持有指定物品 id。
     *
     * @param itemId 精确物品 id（如 {@code "minecraft:diamond_sword"}），空字符串表示无限制
     * @return itemId 为空时返回 true（不限制物品）
     */
    public static boolean heldItemMatches(LivingEntity entity, String itemId) {
        if (itemId == null || itemId.isEmpty()) return true;
        if (entity == null) return false;
        return stackMatches(entity.getMainHandItem(), itemId)
                || stackMatches(entity.getOffhandItem(), itemId);
    }

    /** 物品堆是否匹配指定 id */
    public static boolean stackMatches(ItemStack stack, String itemId) {
        if (itemId == null || itemId.isEmpty()) return true;
        if (stack == null || stack.isEmpty()) return false;
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return id != null && id.toString().equals(itemId);
    }

    /** 物品堆的精确 id，取不到时返回空字符串 */
    public static String itemIdOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "";
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return id != null ? id.toString() : "";
    }
}
