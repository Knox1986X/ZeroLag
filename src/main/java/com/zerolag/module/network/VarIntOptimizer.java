package com.zerolag.module.network;

import io.netty.buffer.ByteBuf;

/**
 * Branchless O(1) VarInt byte-length lookup table and packed multi-byte Netty VarInt writer.
 */
public final class VarIntOptimizer {
    private static final int[] VARINT_EXACT_BYTE_LENGTHS = {
            5, 5, 5, 5, 4, 4, 4, 4, 4, 4, 4, 3, 3, 3, 3, 3,
            3, 3, 2, 2, 2, 2, 2, 2, 2, 1, 1, 1, 1, 1, 1, 1, 1
    };

    private VarIntOptimizer() {}

    public static int getByteSize(int value) {
        return VARINT_EXACT_BYTE_LENGTHS[Integer.numberOfLeadingZeros(value)];
    }

    public static ByteBuf write(ByteBuf buf, int value) {
        if ((value & ~0x7F) == 0) {
            buf.writeByte(value);
        } else if ((value & ~0x3FFF) == 0) {
            int w = ((value & 0x7F | 0x80) << 8) | (value >>> 7);
            buf.writeShort(w);
        } else if ((value & ~0x1FFFFF) == 0) {
            int w = ((value & 0x7F | 0x80) << 16)
                    | (((value >>> 7) & 0x7F | 0x80) << 8)
                    | (value >>> 14);
            buf.writeMedium(w);
        } else if ((value & ~0x0FFFFFFF) == 0) {
            int w = ((value & 0x7F | 0x80) << 24)
                    | (((value >>> 7) & 0x7F | 0x80) << 16)
                    | (((value >>> 14) & 0x7F | 0x80) << 8)
                    | (value >>> 21);
            buf.writeInt(w);
        } else {
            int w = ((value & 0x7F | 0x80) << 24)
                    | (((value >>> 7) & 0x7F | 0x80) << 16)
                    | (((value >>> 14) & 0x7F | 0x80) << 8)
                    | (((value >>> 21) & 0x7F | 0x80));
            buf.writeInt(w);
            buf.writeByte(value >>> 28);
        }
        return buf;
    }
}
