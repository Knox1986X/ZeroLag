package com.zerolag.module.network;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VarIntOptimizerTest {

    private static int vanillaByteSize(int value) {
        for (int i = 1; i < 5; i++) {
            if ((value & -1 << i * 7) == 0) {
                return i;
            }
        }
        return 5;
    }

    private static void writeVanillaVarInt(ByteBuf out, int value) {
        while ((value & -128) != 0) {
            out.writeByte((value & 127) | 128);
            value >>>= 7;
        }
        out.writeByte(value);
    }

    @Test
    void byteSizeAndEncodingMatchVanillaAcrossAllBoundaries() {
        List<Integer> samples = new ArrayList<>(List.of(
                0, 1, 2, 126, 127, 128, 129,
                16383, 16384, 16385,
                2097151, 2097152, 2097153,
                268435455, 268435456, 268435457,
                -1, -2, -128, Integer.MIN_VALUE, Integer.MAX_VALUE
        ));
        for (int shift = 0; shift < 32; shift++) {
            int base = 1 << shift;
            samples.add(base - 1);
            samples.add(base);
            samples.add(base + 1);
        }

        ByteBuf expectedBuf = Unpooled.buffer(8);
        ByteBuf actualBuf = Unpooled.buffer(8);
        try {
            for (int value : samples) {
                assertEquals(vanillaByteSize(value), VarIntOptimizer.getByteSize(value),
                        "Byte size mismatch for value=" + value);

                expectedBuf.clear();
                actualBuf.clear();
                writeVanillaVarInt(expectedBuf, value);
                VarIntOptimizer.write(actualBuf, value);

                assertEquals(expectedBuf.readableBytes(), actualBuf.readableBytes(),
                        "Encoded length mismatch for value=" + value);
                assertEquals(VarIntOptimizer.getByteSize(value), actualBuf.readableBytes(),
                        "Declared byteSize != written bytes for value=" + value);
                assertEquals(expectedBuf, actualBuf,
                        "Encoded bytes mismatch for value=" + value);
            }
        } finally {
            expectedBuf.release();
            actualBuf.release();
        }
    }
}
