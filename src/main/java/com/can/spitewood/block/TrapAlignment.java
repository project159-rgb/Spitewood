package com.can.spitewood.block;

import net.minecraft.util.StringRepresentable;

/**
 * Sentinel alignment state for Spitewood trap blocks.
 * <ul>
 *   <li>{@link #WILD}: default natural/unaligned trap (targets all living entities).</li>
 *   <li>{@link #TEMP}: temporarily aligned by a Sentinel splash/lingering potion (targets only {@code Enemy}).</li>
 *   <li>{@link #PERMANENT}: permanently locked via Bone Meal while {@link #TEMP} (targets only {@code Enemy}, preserved on Silk Touch).</li>
 * </ul>
 */
public enum TrapAlignment implements StringRepresentable {
    WILD("wild", 0xFFFFFFFF),
    TEMP("temp", 0xFFA0E8F5),
    PERMANENT("permanent", 0xFF72E2F0);

    private final String serializedName;
    private final int tintColor;

    TrapAlignment(String serializedName, int tintColor) {
        this.serializedName = serializedName;
        this.tintColor = tintColor;
    }

    @Override
    public String getSerializedName() {
        return this.serializedName;
    }

    public boolean isSentinel() {
        return this != WILD;
    }

    public int getTintColor() {
        return this.tintColor;
    }
}
