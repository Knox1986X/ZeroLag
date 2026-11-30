package com.zerolag.util;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * Cached immutable enum arrays to avoid repeated {@code Enum.values()} defensive array cloning
 * inside hot simulation and rendering loops.
 */
public final class ZeroLagConstants {
    public static final Direction[] DIRECTIONS = Direction.values();
    public static final Direction[] HORIZONTAL_DIRECTIONS = new Direction[]{
            Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
    };
    public static final Direction[] VERTICAL_DIRECTIONS = new Direction[]{
            Direction.UP, Direction.DOWN
    };
    public static final EquipmentSlot[] EQUIPMENT_SLOTS = EquipmentSlot.values();

    private ZeroLagConstants() {}
}
